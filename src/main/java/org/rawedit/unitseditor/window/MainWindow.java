package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.effect.Blend;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.ColorInput;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.NotificationCenter;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.launcher.GameLauncher;
import org.rawedit.unitseditor.launcher.SteamGameLauncher;
import org.rawedit.unitseditor.components.Copilot;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.SystemMonitorComponent;
import org.rawedit.unitseditor.components.terminal.TerminalConsole;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.components.editors.TextEditor;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.scenicview.ScenicView;

import java.io.File;
import java.util.HashMap;
import java.util.Queue;

public class MainWindow extends BaseWindow implements SteamGameLauncher.Callback, GameLauncher.Callback {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String BUNDLE = "org.rawedit.unitseditor.bundle.main";
    public static final String TITLE = "Units Editor";

    private static final Logger log = Logger.getClientInstance();

    private static final int DIVIDER_RECALIBRATION_DELAY = 50;

    private final HashMap<ToggleButton, SidebarItem> editorSidebarItems = new HashMap<>();

    private final SettingsManager settings = SettingsManager.getInstance();

    private final SteamGameLauncher steamLauncher = new SteamGameLauncher();
    private final GameLauncher gameLauncher = new GameLauncher();
    private Thread gameThread = null;

    @FXML
    private VBox root;
    private IslandsTitleBar titleBar;

    @FXML
    private BorderPane borderPane;
    @FXML
    private MenuBar menuBar;
    private Button playButton;
    private Button stopButton;

    @FXML
    private StackPane centerStackPane;

    @FXML
    private SplitPane main;
    // Left Side Panel
    @FXML
    private VBox leftSidebar;
    @FXML
    private VBox leftSidebarBottom;
    @FXML
    private ToggleButton projectExplorerButton;
    @FXML
    private ToggleButton terminalButton;
    private TerminalConsole terminalConsole;
    private Node leftPanel;
    // Main Window
    @FXML
    private SplitPane centerSplit;
    @FXML
    private ProjectExplorer projectExplorer;
    @FXML
    private Copilot copilot;
    private SystemMonitorComponent systemMonitor;
    // Right Side Panel
    @FXML
    private VBox mainRightSidebar;
    @FXML
    private VBox rightSidebar;
    @FXML
    private VBox rightSidebarBottom;
    @FXML
    private ToggleButton copilotButton;
    @FXML
    private ToggleButton monitorButton;
    private Node rightPanel;
    // Bottom Panel
    private Node bottomPanel;
    // Status Bar
    @FXML
    private HBox bottomBarContent;
    @FXML
    private ProgressNotificationCenter progressCenter;
    @FXML
    private EditorArea tabPane;

    @Override
    public void putArguments(Queue<Object> args) {
        super.putArguments(args);
        if (!args.isEmpty()) {
            Instance.project = (Project) args.poll();
        }
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Setup resize handler and title bar
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 1280, 720, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        borderPane.setTop(null); // Move MenuBar out of BorderPane to allow custom title bar
        titleBar = new IslandsTitleBar.Builder(root, stage)
                .setTitle(Instance.project.name())
                .enableMaximize(true)
                .setCustomContent(createTitleBarContent())
                .install();
        root.setStyle("-fx-background-radius: 8px");
        titleBar.updateCloseButtonCorner(8);
        stage.maximizedProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal) {
                root.setStyle("-fx-background-radius: 0px; -fx-border-radius: 0px");
                titleBar.updateCloseButtonCorner(0);
            } else {
                root.setStyle("-fx-background-radius: 8px; -fx-border-radius: 8px");
                titleBar.updateCloseButtonCorner(8);
            }
        });
        // Initialize Instance
        Instance.loadResources();
        if (settings.getGlobal().getBool(ProgramSettings.KEY_ENABLE_AI)) {
            Instance.loadKnowledgeBase();
        }
        Instance.addOpenEditorListener(this::openEditor);
        Instance.addForceOpenEditorListener(this::forceOpenEditor);
        Instance.addCloseSidePanelListener(this::closeCurrentSidePanel);
        // Initialize UI
        projectExplorer.setRootDirectory(Instance.project.data());
        projectExplorer.setContextMenuSupplier(this::createProjectExplorerContextMenu);
        projectExplorer.setOnFileDoubleClicked(this::openFile);
        projectExplorerButton.setSelected(projectExplorer.isVisible());
        leftPanel = projectExplorer;
        // Notification Center
        NotificationCenter notificationCenter = NotificationManager.getInstance().getNotificationCenter();
        centerStackPane.getChildren().add(notificationCenter);
        SidebarItem notificationItem = NotificationManager.getInstance().getSideBarItem();
        notificationItem.button().setOnAction(e ->
                openRightPanel(notificationItem.button(), notificationItem.content()));
        mainRightSidebar.getChildren().addFirst(notificationItem.button());
        // Copilot
        copilot = new Copilot();
        copilot.setVisible(false);
        copilot.setOnCollapseClicked(() -> openRightPanel(copilotButton, copilot));
        // System Monitor
        systemMonitor = new SystemMonitorComponent();
        systemMonitor.setVisible(false);
        // Tab Pane
        tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal instanceof EditorTab tab) {
                addSidePanels(tab.getEditor());
                addBottomBarContent(tab.getEditor());
            } else {
                editorSidebarItems.clear();
                rightSidebar.getChildren().clear();
                leftSidebar.getChildren().clear();
                rightSidebarBottom.getChildren().clear();
                leftSidebarBottom.getChildren().clear();
                bottomBarContent.getChildren().clear();
            }
        });
        setOnCloseEvent(event -> {
            GLContext.getInstance().cleanup();
            IconManager.clearCache();
            systemMonitor.dispose();
            if (terminalConsole != null) terminalConsole.dispose();
            tabPane.closeAll();
            if (Instance.fileWatcher != null)
                Instance.fileWatcher.stop();
        });
        steamLauncher.setCallback(this);
        steamLauncher.setModPath(Instance.project.modPath());
        gameLauncher.setCallback(this);
        gameLauncher.setModPath(Instance.project.modPath());
    }

    private void closeCurrentSidePanel(Boolean side) {
        Node panel = side == SidebarItem.LEFT ? leftPanel : rightPanel;
        editorSidebarItems.values().stream()
                .filter(item -> item.side() == side && item.content() == panel)
                .findFirst()
                .ifPresent(trigger -> {
                    if (side == SidebarItem.LEFT) {
                        openLeftPanel(trigger.button(), trigger.content());
                    } else {
                        openRightPanel(trigger.button(), trigger.content());
                    }
                });
    }

    private void forceOpenEditor(File file, String s) {
        Editor editor = switch (s.toLowerCase()) {
            case "txt" -> {
                TextEditor textEditor = new TextEditor();
                textEditor.loadFile(file);
                yield textEditor;
            }
            default -> null;
        };
        if (editor != null) {
            tabPane.addEditor(editor);
            addSidePanels(editor);
        }
    }

    private void openEditor(File file, EditorDestination<?> destination) {
        openFile(file);
        EditorTab tab = tabPane.getOpenTabs().get(file);
        if (tab != null) {
            Editor editor = tab.getEditor();
            editor.gotoDestination(destination);
            addSidePanels(editor);
        }
    }

    private void addSidePanels(Editor editor) {
        leftSidebar.getChildren().clear();
        rightSidebar.getChildren().clear();
        leftSidebarBottom.getChildren().clear();
        rightSidebarBottom.getChildren().clear();
        editorSidebarItems.clear();
        for (SidebarItem item : editor.sidebarItems()) {
            ToggleButton b = item.button();
            if (b.getTooltip() == null) {
                b.setTooltip(new Tooltip(editor.getClass().getSimpleName()));
            }
            b.setOnAction(this::toggleEditorButton);
            editorSidebarItems.put(b, item);
            if (item.bottom()) {
                if (item.side() == SidebarItem.LEFT) {
                    leftSidebarBottom.getChildren().add(b);
                } else {
                    rightSidebarBottom.getChildren().add(b);
                }
            } else if (item.side() == SidebarItem.LEFT) {
                leftSidebar.getChildren().add(b);
            } else {
                rightSidebar.getChildren().add(b);
            }
        }
    }

    private void addBottomBarContent(Editor editor) {
        bottomBarContent.getChildren().clear();
        Node[] nodes = editor.bottomBarItems();
        bottomBarContent.getChildren().addAll(nodes);
    }

    private Node[] createTitleBarContent() {
        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button settingsButton = new Button();
        settingsButton.getStyleClass().add("icon-button");
        SvgImageView svg = new SvgImageView();
        svg.setPath("/org/rawedit/unitseditor/assets/icons/settings.svg");
        svg.setFitWidth(20);
        svg.setFitHeight(20);
        svg.setOpacity(0.66);
        settingsButton.setGraphic(svg);
        settingsButton.setStyle("-fx-padding: 4px");
        settingsButton.setOnAction(this::openProgramSettings);

        Label projectNameLabel = new Label();
        projectNameLabel.setText(Instance.project.modPath());
        projectNameLabel.getStyleClass().add("section-header");

        playButton = new Button();
        playButton.getStyleClass().add("icon-button");
        playButton.setGraphic(createPlayGraphic(false));
        playButton.setStyle("-fx-padding: 2px");
        playButton.setOnAction(this::playGame);

        stopButton = new Button();
        stopButton.getStyleClass().add("icon-button");
        stopButton.setGraphic(createStopGraphic(false));
        stopButton.setStyle("-fx-padding: 2px");
        stopButton.setOnAction(this::stopGame);
        stopButton.setVisible(false);
        stopButton.setManaged(false);

        Region spacer20px = new Region();
        spacer20px.setPrefWidth(20);

        return new Node[]{
                menuBar,
                spacer,
                projectNameLabel,
                playButton,
                stopButton,
                spacer20px,
                settingsButton
        };
    }

    private Node createPlayGraphic(boolean filled) {
        SvgImageView play = new SvgImageView();
        play.setFitHeight(24);
        play.setFitWidth(24);
        play.setPath("/org/rawedit/unitseditor/assets/icons/play_arrow.svg");
        if (!filled) {
            play.setEffect(new Blend(
                    BlendMode.MULTIPLY,
                    new ColorAdjust(),
                    new ColorInput(
                            0, 0,
                            play.getFitWidth(), play.getFitHeight(),
                            Color.web("#57965c")
                    )
            ));
            SvgImageView playClip = new SvgImageView();
            playClip.setFitWidth(24);
            playClip.setFitHeight(24);
            playClip.setPath("/org/rawedit/unitseditor/assets/icons/play_arrow.svg");
            play.setClip(playClip);
        }
        return play;
    }

    private Node createStopGraphic(boolean filled) {
        SvgImageView stop = new SvgImageView();
        stop.setFitHeight(24);
        stop.setFitWidth(24);
        stop.setPath("/org/rawedit/unitseditor/assets/icons/stop.svg");
        if (!filled) {
            stop.setEffect(new Blend(
                    BlendMode.MULTIPLY,
                    new ColorAdjust(),
                    new ColorInput(
                            0, 0,
                            stop.getFitWidth(), stop.getFitHeight(),
                            Color.web("#ea6d6d")
                    )
            ));
            SvgImageView stopClip = new SvgImageView();
            stopClip.setFitWidth(24);
            stopClip.setFitHeight(24);
            stopClip.setPath("/org/rawedit/unitseditor/assets/icons/stop.svg");
            stop.setClip(stopClip);
        }
        return stop;
    }

    // -----------------
    // JavaFX Actions --
    // -----------------

    @FXML
    private void collapseProjectExplorer(ActionEvent actionEvent) {
        openLeftPanel(projectExplorerButton, projectExplorer);
    }

    @FXML
    private void toggleProjectExplorer() {
        collapseProjectExplorer(null);
    }

    @FXML
    private void toggleCopilot() {
        // Open/Close copilot window here
        openRightPanel(copilotButton, copilot);
    }

    @FXML
    private void toggleMonitor() {
        openRightPanel(monitorButton, systemMonitor);
    }

    @FXML
    private void toggleTerminal() {
        if (terminalConsole == null) {
            terminalConsole = new TerminalConsole();
        }
        openBottomPanel(terminalButton, terminalConsole);
    }

    private void toggleEditorButton(ActionEvent actionEvent) {
        ToggleButton b = (ToggleButton) actionEvent.getSource();
        SidebarItem item = editorSidebarItems.get(b);
        if (item.bottom()) {
            openBottomPanel(item.button(), item.content());
        } else if (item.side() == SidebarItem.LEFT) {
            openLeftPanel(item.button(), item.content());
        } else {
            openRightPanel(item.button(), item.content());
        }
    }

    /**
     * Toggles a panel on the left side of the view. It considers the state of the panel. And swaps panels if required.
     *
     * @param trigger The trigger the panel was opened with
     * @param content The content to open, can be null to close regardless of the state.
     */
    private void openLeftPanel(ToggleButton trigger, Node content) {
        boolean same = leftPanel == content;
        // Remove Panel if panel is Visible
        if (leftPanel != null && leftPanel.isVisible()) {
            double pos;
            if (main.getDividerPositions().length > 1) pos = main.getDividerPositions()[1];
            else {
                pos = -1;
            }
            main.setDividerPosition(0, 0.0);
            main.getItems().remove(leftPanel);
            if (pos >= 0) {
                new Thread(() -> {
                    try {
                        Thread.sleep(DIVIDER_RECALIBRATION_DELAY);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                    Platform.runLater(() -> main.setDividerPosition(0, pos));
                }).start();
            }
            leftPanel.setVisible(false);
            leftPanel = null;
            trigger.setSelected(false);
        }
        // Add Panel if references differ
        if (content != null && !same) {
            main.getItems().addFirst(content);
            main.setDividerPosition(0, 0.3);
            leftPanel = content;
            leftPanel.setVisible(true);
            trigger.setSelected(true);
        }
        // Deselect Buttons
        for (Node n : projectExplorerButton.getParent().getChildrenUnmodifiable()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
        for (Node n : leftSidebar.getChildren()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
    }

    /**
     * Toggles a panel on the right side of the view. It considers the state of the panel. And swaps panels if
     * required.
     *
     * @param trigger The trigger the panel was opened with
     * @param content The content to open, can be null to close regardless of the state.
     */
    private void openRightPanel(ToggleButton trigger, Node content) {
        boolean same = rightPanel == content;
        // Remove Panel if panel is Visible
        if (rightPanel != null && rightPanel.isVisible()) {
            double zeroDivider = main.getDividerPositions()[0];
            main.setDividerPosition(1, 1.0);
            main.getItems().remove(rightPanel);
            new Thread(() -> {
                try {
                    Thread.sleep(DIVIDER_RECALIBRATION_DELAY);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                Platform.runLater(() -> main.setDividerPosition(0, zeroDivider));
            }).start();
            rightPanel.setVisible(false);
            rightPanel = null;
            trigger.setSelected(false);
        }
        // Add Panel if references differ
        if (content != null && !same) {
            main.getItems().addLast(content);
            main.setDividerPosition(1, 0.7);
            rightPanel = content;
            rightPanel.setVisible(true);
            trigger.setSelected(true);
        }
        // Deselect Buttons
        for (Node n : copilotButton.getParent().getChildrenUnmodifiable()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
        for (Node n : rightSidebar.getChildren()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
    }

    /**
     * Toggles a panel at the bottom of the view, below the project explorer/editor area. Left- and right-bottom
     * triggers share this single panel slot, since there is only one physical area at the bottom of the window.
     *
     * @param trigger The trigger the panel was opened with
     * @param content The content to open, can be null to close regardless of the state.
     */
    private void openBottomPanel(ToggleButton trigger, Node content) {
        boolean same = bottomPanel == content;
        // Remove Panel if panel is Visible
        if (bottomPanel != null && bottomPanel.isVisible()) {
            centerSplit.setDividerPosition(0, 1.0);
            centerSplit.getItems().remove(bottomPanel);
            bottomPanel.setVisible(false);
            bottomPanel = null;
            trigger.setSelected(false);
        }
        // Add Panel if references differ
        if (content != null && !same) {
            centerSplit.getItems().addLast(content);
            centerSplit.setDividerPosition(0, 0.7);
            bottomPanel = content;
            bottomPanel.setVisible(true);
            trigger.setSelected(true);
        }
        // Deselect Buttons in both bottom columns, since they share this one panel slot
        for (Node n : leftSidebarBottom.getChildren()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
        for (Node n : rightSidebarBottom.getChildren()) {
            if (n instanceof ToggleButton tb && tb != trigger) {
                tb.setSelected(false);
            }
        }
    }

    @FXML
    private void openProgramSettings(ActionEvent evt) {
        ProgramSettingsWindow window = (ProgramSettingsWindow) new WindowBuilder()
                .setLayoutFile(ProgramSettingsWindow.LAYOUT)
                .setTitle(ProgramSettingsWindow.TITLE)
                .setResourceBundle(ProgramSettingsWindow.BUNDLE)
                .setCustomTitleBar(true)
                .setMinHeight(460).setMinWidth(600)
                .create();
        window.setOnSettingsChanged(() -> {
            // Update Components after settings change
            copilot.updateLargeLanguageModel();
        });
    }

    private void playGame(ActionEvent evt) {
        if (gameThread == null) {
            ProgressIndicator progressIndicator = new ProgressIndicator();
            progressIndicator.getStyleClass().add("white");
            progressIndicator.setPrefWidth(24);
            progressIndicator.setPrefHeight(24);
            playButton.setGraphic(progressIndicator);
            playButton.getStyleClass().add("success");
            stopButton.setVisible(true);
            stopButton.setManaged(true);
            gameThread = new Thread(() -> {
                int vendor = settings.getGlobal().getInt(ProgramSettings.KEY_GAME_VENDOR);
                if (vendor == 0) {
                    try {
                        steamLauncher.launchGame();
                    } catch (SteamGameLauncher.GameLaunchException e) {
                        log.error(e);
                        Platform.runLater(() -> stopGame(null));
                    }
                } else if (vendor == 1) {
                    // Start game by .exe
                    gameLauncher.launchGame();
                }
                Platform.runLater(() -> stopGame(null));
            });
            gameThread.start();
        }
    }

    private void stopGame(ActionEvent evt) {
        playButton.setGraphic(createPlayGraphic(false));
        playButton.getStyleClass().remove("success");
        stopButton.setGraphic(createStopGraphic(false));
        stopButton.getStyleClass().remove("error");
        stopButton.setVisible(false);
        stopButton.setManaged(false);
        if (gameThread != null) {
            int vendor = settings.getGlobal().getInt(ProgramSettings.KEY_GAME_VENDOR);
            if (vendor == 0) {
                steamLauncher.stopGame();
            } else if (vendor == 1) {
                gameLauncher.stopGame();
            }
            gameThread.interrupt();
            gameThread = null;
        }
    }

    @FXML
    private void closeProgram() {
        hideWindow();
    }

    @FXML
    private void openScenicView() {
        ScenicView.show(scene);
    }

    // --------------------
    // Private Functions --
    // --------------------

    private ContextMenu createProjectExplorerContextMenu(TreeView<ProjectExplorer.FileTreeItem> treeView) {
        ContextMenu menu = new ContextMenu();
        final TreeItem<ProjectExplorer.FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
        boolean isDir = selected != null && selected.getValue().file().isDirectory();
        boolean isFile = selected != null && selected.getValue().file().isFile();
        boolean isData = isDir && selected.getValue().file().getName().equalsIgnoreCase("Data");
        if (!isDir) {
            MenuItem openItem = new MenuItem("Open");
            openItem.setOnAction(e -> {
                if (selected != null) {
                    // Open File
                    openFile(selected.getValue().file());
                }
            });
            menu.getItems().add(openItem);
        }

        MenuItem revealItem = new MenuItem("Reveal in Explorer");
        revealItem.setOnAction(e -> {
            if (selected != null) {
                ProjectExplorer.revealInExplorer(selected.getValue().file());
            }
        });
        menu.getItems().add(revealItem);

        if (isData) {
            MenuItem projectSettingsItem = new MenuItem("Project Settings");
            projectSettingsItem.setOnAction(e -> new WindowBuilder()
                    .setLayoutFile(ProjectSettingsWindow.LAYOUT)
                    .setTitle(ProjectSettingsWindow.TITLE)
                    .setResourceBundle(ProjectSettingsWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(460).setMinWidth(600)
                    .create());
            menu.getItems().add(projectSettingsItem);
        }

        return menu;
    }

    private void openFile(File file) {
        if (!file.exists() || file.isDirectory()) return;
        System.out.println("Opening file: " + file.getAbsolutePath());
        Editor editor = tabPane.openFile(file);
        if (editor != null) {
            addSidePanels(editor);
        }
    }

    // ──────────────────────────
    // Steam Launcher Callback ──
    // ──────────────────────────

    @Override
    public void onGameStarted() {
        Platform.runLater(() -> {
            playButton.setGraphic(createPlayGraphic(true));
            stopButton.setGraphic(createStopGraphic(true));
            stopButton.getStyleClass().add("error");
        });
    }
}
