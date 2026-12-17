import asyncio
from types import SimpleNamespace as NS
from unittest.mock import AsyncMock

import aiohttp

from bot.forum import ATTACHMENT_LIMIT, ForumLifecycle


def attachment(name, kind, size=6):
    return NS(filename=name, content_type=kind, size=size,
              url=f'https://cdn.example/{name}?signed=example', read=AsyncMock(return_value=b'sample'))


def create_report(files=(), replies=(), failure=None):
    author = NS(id=7, display_name='Reporter')
    starter = NS(id=42, author=author, content='A report', attachments=files)

    async def history(**kwargs):
        assert kwargs['after'] is starter and kwargs['oldest_first'] and kwargs['limit'] is None
        assert kwargs['before'] is not None
        for user, file in replies:
            yield NS(author=NS(id=user), attachments=[file])

    thread = NS(id=42, starter_message=starter, name='Report', parent=NS(name='android-help'),
                applied_tags=[], jump_url='https://discord.example/report', history=history)

    async def upload(repo, thread_id, index, filename, data):
        assert thread_id == 42 and data == b'sample'
        if failure:
            raise failure
        return f'https://raw.example/{thread_id}/{index}-{filename}'

    bot = ForumLifecycle()
    bot.guild_id, bot.user = 1, NS(id=2)
    bot.forum_lock = asyncio.Lock()
    bot.thread_for_id = AsyncMock(return_value=thread)
    bot.post_state = lambda _: 'New'
    bot.is_moderator = lambda _: True
    bot.state = NS(issue_for=lambda _: None, link=lambda *_: None, mark=lambda *_: None)
    bot.state_mark = lambda _: ''
    bot.transition = AsyncMock()
    bot.problems = {}
    bot.gh = NS(can_write=True, copy_attachment=AsyncMock(side_effect=upload),
                create_issue=AsyncMock(return_value={'number': 1}))
    payload = NS(guild_id=1, user_id=3, member=NS(), channel_id=42, message_id=42, emoji=NS(name='🐙'))
    asyncio.run(bot.on_raw_reaction_add(payload))
    bot.gh.create_issue.assert_awaited_once()
    return bot.gh.create_issue.call_args.args[2], bot


def test_reports_archive_author_files_in_message_order():
    image = attachment('shot.png', 'image/png')
    video = attachment('clip.mp4', 'video/mp4')
    other = attachment('other.png', 'image/png')
    body, bot = create_report([image], [(9, other), (7, video)])
    assert body.index('### Attachments') < body.index('![shot.png](<https://raw.example/42/1-shot.png>)')
    assert body.index('1-shot.png') < body.index('[clip.mp4 (6 bytes)](<https://raw.example/42/2-clip.mp4>)')
    assert 'other.png' not in body and bot.gh.copy_attachment.await_count == 2
    other.read.assert_not_awaited()


def test_size_and_permission_failures_keep_links_and_create_issue():
    large = attachment('large.mp4', 'video/mp4', ATTACHMENT_LIMIT + 1)
    image = attachment('shot.png', 'image/png')
    later = attachment('later.png', 'image/png')
    body, bot = create_report([large, image, later], failure=aiohttp.ClientResponseError(None, (), status=403))
    assert all(file.url in body for file in (large, image, later))
    assert body.count('(Discord link, expires)') == 3
    assert 'exceeds the 100 MB copy limit' in body
    assert list(bot.problems) == ['attachments'] and bot.gh.copy_attachment.await_count == 1
    large.read.assert_not_awaited()
    later.read.assert_not_awaited()


def test_reports_without_attachments_omit_the_section():
    body, bot = create_report()
    assert '### Attachments' not in body
    bot.gh.copy_attachment.assert_not_awaited()


def test_first_copy_creates_parentless_branch_and_pins_the_raw_link(monkeypatch):
    from bot.main import GitHub

    monkeypatch.setenv('ATTACHMENTS_REPO', 'example/archive')
    monkeypatch.setenv('ATTACHMENTS_BRANCH', 'reports/media')
    client = GitHub(None)
    client.json = AsyncMock(side_effect=aiohttp.ClientResponseError(None, (), status=404))
    client._attachment_request = AsyncMock(side_effect=[
        {'sha': 'tree'}, {'sha': 'root'}, None, {'commit': {'sha': 'saved'}},
    ])
    url = asyncio.run(client.copy_attachment('example/issues', 42, 1, 'photo.png', b'sample'))
    tree, commit, ref, upload = [call.args for call in client._attachment_request.call_args_list]
    assert tree[:2] == ('POST', 'repos/example/archive/git/trees')
    assert commit[2]['tree'] == 'tree' and commit[2]['parents'] == []
    assert ref[2] == {'ref': 'refs/heads/reports/media', 'sha': 'root'}
    assert upload == ('PUT', 'repos/example/archive/contents/42/1-photo.png', {
        'message': 'Archive Discord report attachment', 'branch': 'reports/media', 'content': 'c2FtcGxl',
    })
    assert url == 'https://raw.githubusercontent.com/example/archive/saved/42/1-photo.png'
