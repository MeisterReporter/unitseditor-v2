package org.rawedit.unitseditor.components.terminal;

import com.pty4j.PtyProcess;
import com.pty4j.WinSize;
import com.techsenger.jeditermfx.core.ProcessTtyConnector;
import com.techsenger.jeditermfx.core.util.TermSize;

import java.nio.charset.Charset;

/**
 * Connects a JediTermFX widget to a real {@link PtyProcess}, so the terminal behaves like an actual OS shell
 * (interactive programs, cursor addressing, resizing, etc.).
 */
public class PtyTtyConnector extends ProcessTtyConnector {

    private final PtyProcess process;

    public PtyTtyConnector(PtyProcess process, Charset charset) {
        super(process, charset);
        this.process = process;
    }

    @Override
    public void resize(TermSize termSize) {
        if (isConnected()) {
            process.setWinSize(new WinSize(termSize.getColumns(), termSize.getRows()));
        }
    }

    @Override
    public boolean isConnected() {
        return process.isAlive();
    }

    @Override
    public String getName() {
        return "Local";
    }
}
