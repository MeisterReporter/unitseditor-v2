package org.rawedit.unitseditor.components.terminal;

import org.rawedit.unitseditor.agent.AgentLock;
import com.pty4j.PtyProcess;
import com.pty4j.PtyProcessBuilder;
import com.techsenger.jeditermfx.ui.DefaultHyperlinkFilter;
import com.techsenger.jeditermfx.ui.JediTermFxWidget;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.rawedit.javafx.FXMLUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.global.OSUtil;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * The panel opened from the bottom-left sidebar's Terminal icon. Hosts a pinned, non-closable "Log" tab (a
 * read-only, ANSI-colored view of {@link System#out}, fed by {@link TerminalOutputCapture}) and any number of
 * closable real terminal tabs (real shell processes via pty4j/JediTermFX), added through a "+" tab.
 * <p>
 * The Log tab intentionally does NOT use a {@link JediTermFxWidget} - "word wrap" and a scroll-position toggle are
 * plain-text-area concepts, not terminal-grid ones (a PTY has a fixed column width; wrapping is inherent to it, not
 * toggleable). It uses RichTextFX's {@link CodeArea} instead, same as the other editors in this project.
 */
public class TerminalConsole extends VBox {

    private static final String TERMINAL_LOG_CSS = "/org/rawedit/unitseditor/assets/css/terminal-log.css";
    private static final int MAX_LOG_LINES = 5000;

    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
            Language.getLocale(), getClass().getClassLoader());

    private final TabPane tabPane = new TabPane();
    private final Tab addTab;

    private final List<RunningTerminal> runningTerminals = new ArrayList<>();
    private Consumer<String> logListener;

    private int terminalCounter = 0;

    private record RunningTerminal(Tab tab, JediTermFxWidget widget, PtyTtyConnector connector) {
    }

    public TerminalConsole() {
        super();
        getStyleClass().add("no-padding");
        tabPane.getStyleClass().add("no-padding");
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        Tab logTab = buildLogTab();
        addTab = buildAddTab();
        tabPane.getTabs().addAll(logTab, addTab);
        tabPane.getSelectionModel().select(logTab);
        tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab == addTab) {
                Tab created = addTerminalTab();
                Platform.runLater(() -> tabPane.getSelectionModel().select(created));
            }
        });

        getChildren().add(tabPane);
        setPrefHeight(300);
    }

    // -----------
    // Log tab  --
    // -----------

    private Tab buildLogTab() {
        Tab tab = new Tab(bundle.getString("terminal.log"));
        tab.setClosable(false);

        CodeArea logArea = new CodeArea();
        logArea.setEditable(false);
        logArea.setWrapText(false);
        logArea.getStyleClass().add("terminal-log-area");
        logArea.getStylesheets().add(FXMLUtils.loadCSS(TERMINAL_LOG_CSS));
        logArea.setStyle("-fx-font-family: '" + IslandsTerminalSettingsProvider.resolveFontFamily() + "'; "
                + "-fx-font-size: " + IslandsTerminalSettingsProvider.resolveFontSize() + "px;");
        HBox.setHgrow(logArea, Priority.ALWAYS);

        ToggleButton wrapButton = buildLogToolButton("wrap_text.svg", "terminal.word_wrap");
        wrapButton.setSelected(false);
        logArea.setWrapText(wrapButton.isSelected());
        wrapButton.selectedProperty().addListener((obs, old, selected) -> logArea.setWrapText(selected));

        ToggleButton autoscrollButton = buildLogToolButton("vertical_align_bottom.svg", "terminal.autoscroll");
        autoscrollButton.setSelected(true);
        autoscrollButton.selectedProperty().addListener((obs, old, selected) -> {
            if (selected) {
                logArea.moveTo(logArea.getLength());
                logArea.requestFollowCaret();
            }
        });

        VBox toolbar = new VBox(4, wrapButton, autoscrollButton);
        toolbar.getStyleClass().add("terminal-log-toolbar");
        toolbar.setAlignment(Pos.TOP_CENTER);
        toolbar.setPadding(new Insets(4));

        VirtualizedScrollPane<CodeArea> logScrollPane = new VirtualizedScrollPane<>(logArea);
        HBox.setHgrow(logScrollPane, Priority.ALWAYS);
        HBox content = new HBox(toolbar, logScrollPane);
        tab.setContent(content);

        logListener = chunk -> Platform.runLater(
                () -> appendAnsiText(logArea, chunk, autoscrollButton.isSelected()));
        String history = TerminalOutputCapture.getInstance().subscribe(logListener);
        appendAnsiText(logArea, history, false);

        return tab;
    }

    private ToggleButton buildLogToolButton(String iconFile, String tooltipKey) {
        ToggleButton button = new ToggleButton();
        button.getStyleClass().add("icon-button");
        button.setStyle("-fx-padding: 4px;");
        SvgImageView icon = new SvgImageView();
        icon.setPath("/org/rawedit/unitseditor/assets/icons/" + iconFile);
        icon.setFitWidth(14);
        icon.setFitHeight(14);
        button.setGraphic(icon);
        button.setTooltip(new Tooltip(bundle.getString(tooltipKey)));
        return button;
    }

    private void appendAnsiText(CodeArea area, String raw, boolean autoscroll) {
        if (raw.isEmpty()) return;
        List<AnsiTextParser.StyledSegment> segments = AnsiTextParser.parse(raw);

        StringBuilder plainText = new StringBuilder();
        StyleSpansBuilder<Collection<String>> spansBuilder = new StyleSpansBuilder<>();
        for (AnsiTextParser.StyledSegment segment : segments) {
            plainText.append(segment.text());
            spansBuilder.add(segment.styleClasses(), segment.text().length());
        }
        if (plainText.isEmpty()) return;

        int insertAt = area.getLength();
        area.appendText(plainText.toString());
        StyleSpans<Collection<String>> spans = spansBuilder.create();
        area.setStyleSpans(insertAt, spans);

        trimLogHistory(area);
        if (autoscroll) {
            area.moveTo(area.getLength());
            area.requestFollowCaret();
        }
    }

    private void trimLogHistory(CodeArea area) {
        int lineCount = area.getParagraphs().size();
        if (lineCount <= MAX_LOG_LINES) return;
        int cutoffLine = lineCount - MAX_LOG_LINES;
        int cutoffPosition = area.getAbsolutePosition(cutoffLine, 0);
        area.deleteText(0, cutoffPosition);
    }

    // -----------------
    // Terminal tabs  --
    // -----------------

    private Tab buildAddTab() {
        Tab tab = new Tab();
        tab.setClosable(false);
        SvgImageView icon = new SvgImageView();
        icon.setPath("/org/rawedit/unitseditor/assets/icons/add.svg");
        icon.setFitWidth(16);
        icon.setFitHeight(16);
        tab.setGraphic(icon);
        tab.setTooltip(new Tooltip(bundle.getString("terminal.new_tab")));
        return tab;
    }

    private Tab addTerminalTab() {
        terminalCounter++;
        Tab tab = new Tab(bundle.getString("terminal.tab_title") + " " + terminalCounter);
        tab.setClosable(true);

        PtyProcess process;
        try {
            process = startShellProcess();
        } catch (IOException e) {
            Logger.getClientInstance().error("Failed to start terminal shell.");
            Logger.getClientInstance().error(e);
            tab.setContent(new Label(e.getMessage()));
            int insertIndex = tabPane.getTabs().indexOf(addTab);
            tabPane.getTabs().add(insertIndex, tab);
            return tab;
        }

        JediTermFxWidget widget = new JediTermFxWidget(120, 30, new IslandsTerminalSettingsProvider());
        PtyTtyConnector connector = new PtyTtyConnector(process, StandardCharsets.UTF_8);
        widget.setTtyConnector(connector);
        widget.addHyperlinkFilter(new DefaultHyperlinkFilter());
        widget.start();

        tab.setContent(AgentLock.lock(widget.getPane()));

        RunningTerminal running = new RunningTerminal(tab, widget, connector);
        runningTerminals.add(running);
        tab.setOnClosed(event -> closeTerminalTab(running));
        // Closes the tab when the shell exits on its own (e.g. the user typed "exit"), not just when the tab's
        // close button is clicked.
        process.onExit().thenRun(() -> closeTerminalTab(running));

        int insertIndex = tabPane.getTabs().indexOf(addTab);
        tabPane.getTabs().add(insertIndex, tab);
        return tab;
    }

    /**
     * Releases a terminal's resources and removes its tab. Safe to call more than once (e.g. once from the tab's
     * close button and once from the shell process exiting on its own) - only the first call has any effect.
     */
    private void closeTerminalTab(RunningTerminal running) {
        Platform.runLater(() -> {
            if (!runningTerminals.remove(running)) return;
            running.widget().close();
            running.connector().close();
            tabPane.getTabs().remove(running.tab());
        });
    }

    private PtyProcess startShellProcess() throws IOException {
        Map<String, String> envs = new HashMap<>(System.getenv());
        String customShell = SettingsManager.getInstance().getGlobal().getString(ProgramSettings.KEY_TERMINAL_SHELL_PATH);

        String[] command;
        if (customShell != null && !customShell.isBlank()) {
            command = new String[]{customShell};
        } else if (OSUtil.getOS() == OSUtil.OS.WINDOWS) {
            command = new String[]{envs.getOrDefault("COMSPEC", "cmd.exe")};
        } else {
            command = new String[]{envs.getOrDefault("SHELL", "/bin/bash")};
        }
        if (OSUtil.getOS() != OSUtil.OS.WINDOWS) {
            envs.put("TERM", "xterm-256color");
        }

        return new PtyProcessBuilder()
                .setDirectory(Instance.project.path())
                .setCommand(command)
                .setEnvironment(envs)
                .start();
    }

    // -----------
    // Cleanup  --
    // -----------

    /**
     * Terminates every running shell process. Must be called when the main window closes, otherwise shell
     * processes would be orphaned.
     */
    public void dispose() {
        TerminalOutputCapture.getInstance().unsubscribe(logListener);
        for (RunningTerminal running : new ArrayList<>(runningTerminals)) {
            running.widget().close();
            running.connector().close();
        }
        runningTerminals.clear();
    }
}
