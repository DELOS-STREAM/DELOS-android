package com.limelight.nvstream;

import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;

import com.limelight.R;
import com.limelight.nvstream.http.NvHTTP;

import org.junit.Test;

import java.lang.reflect.Field;
import java.net.SocketTimeoutException;

/** Quitting the game that runs on the PC to start another one. */
public class QuitAndLaunchTest {
    @Test
    public void aPcThatNeverAnswersIsSaidInTheAppsWords() throws Exception {
        NvConnection connection = mock(NvConnection.class, CALLS_REAL_METHODS);
        Context app = mock(Context.class);
        when(app.getString(R.string.conn_quit_failed)).thenReturn("not quit");
        Field field = NvConnection.class.getDeclaredField("appContext");
        field.setAccessible(true);
        field.set(connection, app);
        ConnectionContext context = new ConnectionContext();
        context.connListener = mock(NvConnectionListener.class);
        NvHTTP http = mock(NvHTTP.class);
        when(http.quitApp()).thenThrow(new SocketTimeoutException("timeout"));

        assertFalse(connection.quitAndLaunch(http, context));

        verify(context.connListener).displayMessage("not quit");
    }
}
