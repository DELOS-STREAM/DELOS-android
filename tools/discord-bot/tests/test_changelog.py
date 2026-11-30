import os
import tempfile

from bot import changelog as cl
from bot.state import State

SAMPLE = """# Changelog

## [Unreleased]

### Fixed
- **Pending**: not released.

## [1.5.0] - 2026-11-29
_Per-app settings for every stream setting, a tidier stream menu._

### Added
- **Per-app settings**: every setting.

### Fixed
- **Portal glow**: round again.

## [1.4.1] - 2026-11-28
_Problem reports include PlayStation streams._

### Fixed
- **Reports**: PS streams.

[Unreleased]: https://github.com/x/y/compare/v1.5.0...HEAD
[1.5.0]: https://github.com/x/y/compare/v1.4.1...v1.5.0
"""


def test_section_returns_only_that_version():
    body = cl.section(SAMPLE, 'v1.5.0')
    assert body.startswith('_Per-app settings')
    assert '### Added' in body and '### Fixed' in body
    assert 'Reports' not in body and 'Pending' not in body


def test_last_section_stops_at_compare_links():
    body = cl.section(SAMPLE, '1.4.1')
    assert body.endswith('PS streams.')
    assert 'compare' not in body


def test_unknown_version_is_none():
    assert cl.section(SAMPLE, '9.9.9') is None


def test_versions_skip_unreleased_newest_first():
    assert cl.versions(SAMPLE) == ['1.5.0', '1.4.1']


def test_groups_and_summary():
    summary, groups = cl.split_groups(cl.section(SAMPLE, '1.5.0'))
    assert cl.summary_line(cl.section(SAMPLE, '1.5.0')) == 'Per-app settings for every stream setting, a tidier stream menu.'
    assert [g[0] for g in groups] == ['Added', 'Fixed']
    assert groups[1][1] == '- **Portal glow**: round again.'


def test_chunks_respect_limit_and_keep_items_whole():
    items = [f'- **Item {i}**: ' + 'word ' * 40 for i in range(60)]
    parts = cl.chunks('\n'.join(items), 1000)
    assert all(len(p) <= 1000 for p in parts)
    assert ''.join(parts).count('- **Item') == 60          # nothing lost
    assert all(p.startswith('- **Item') for p in parts)   # no item cut in the middle


def test_single_item_longer_than_limit_is_cut():
    parts = cl.chunks('- ' + 'x ' * 3000, 1000)
    assert len(parts) > 1 and all(len(p) <= 1000 for p in parts)


def test_release_kinds():
    assert cl.kind('v1.6.0-beta.1') == 'beta'
    assert cl.kind('v1.6.0-beta.1', flagged=True) == 'beta'
    assert cl.kind('v1.5.0-rc.1') == 'skip'          # only checks that the release build passes
    assert cl.kind('v1.5.0-rc.1', flagged=True) == 'skip'
    assert cl.kind('v1.5.0') == 'release'


def test_first_run_seeds_and_later_runs_report_only_new():
    with tempfile.TemporaryDirectory() as d:
        state = State(os.path.join(d, 's.db'))
        assert state.new_items('releases:r', 'release', ['r@v1.4.0', 'r@v1.5.0']) == []   # old ones never posted
        assert state.new_items('releases:r', 'release', ['r@v1.5.0', 'r@v1.6.0']) == ['r@v1.6.0']
        state.mark('release', 'r@v1.6.0')
        reopened = State(os.path.join(d, 's.db'))   # survives a restart
        assert reopened.new_items('releases:r', 'release', ['r@v1.6.0']) == []


def test_idea_links_follow_issue_until_closed():
    with tempfile.TemporaryDirectory() as d:
        state = State(os.path.join(d, 's.db'))
        state.link('o/android#12', '111')
        state.link('o/apple#3', '222')
        assert state.thread_for('o/android#12') == '111' and state.issue_for('222') == 'o/apple#3'
        assert state.open_links('o/android') == [('o/android#12', '111')]   # per repository
        state.close_link('o/android#12')
        assert state.open_links('o/android') == []          # closed: Done is posted only once
        assert state.issue_for('111') == 'o/android#12'     # a second reaction does not open a duplicate
