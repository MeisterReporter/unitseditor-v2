package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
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
import org.rawedit.unitseditor.components.GameFilesPanel;
import org.rawedit.unitseditor.components.NotificationCenter;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.agent.AgentHub;
import org.rawedit.unitseditor.agent.EditorServices;
import org.rawedit.unitseditor.components.copilot.CopilotPanel;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.RunBar;
import org.rawedit.unitseditor.components.SystemMonitorComponent;
import org.rawedit.unitseditor.components.terminal.TerminalConsole;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EmptyEditorHint;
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
import org.fxmisc.richtext.CodeArea;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.LoggingType;
import org.rawedit.unitseditor.components.HandbookView;
import javafx.scene.control.Alert;
import org.rawedit.unitseditor.Globals;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import org.rawedit.unitseditor.components.ProblemsPanel;
import org.rawedit.unitseditor.problems.ProblemService;
import org.rawedit.unitseditor.docs.TagValidator.Severity;
import org.rawedit.unitseditor.settings.Language;
import java.util.ResourceBundle;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Queue;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String BUNDLE = "org.rawedit.unitseditor.bundle.main";
    public static final String TITLE = "Units Editor";

    private static final Logger log = Logger.getClientInstance();

    private final HashMap<ToggleButton, SidebarItem> editorSidebarItems = new HashMap<>();

    private final SettingsManager settings = SettingsManager.getInstance();

    @FXML
    private VBox root;
    private IslandsTitleBar titleBar;

    @FXML
    private BorderPane borderPane;
    @FXML
    private MenuBar menuBar;
    @FXML
    private Menu editMenu;
    @FXML
    private Menu recentMenu;
    @FXML
    private EmptyEditorHint emptyHint;
    @FXML
    private MenuItem undoItem;
    @FXML
    private MenuItem redoItem;
    @FXML
    private MenuItem findItem;
    @FXML
    private MenuItem replaceItem;
    @FXML
    private MenuItem scenicViewItem;
    @FXML
    private ToggleButton docsButton;
    private HandbookView docsPanel;
    private HandbookWindow handbookWindow;
    private RunBar runBar;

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
    private ToggleButton gameFilesButton;
    private GameFilesPanel gameFiles;
    @FXML
    private ToggleButton terminalButton;
    private TerminalConsole terminalConsole;
    @FXML
    private ToggleButton problemsButton;
    @FXML
    private Button problemsStatus;
    private ProblemService problems;
    private ProblemsPanel problemsPanel;
    private Node leftPanel;
    private double leftWidth = 300;
    // Main Window
    @FXML
    private SplitPane centerSplit;
    @FXML
    private ProjectExplorer projectExplorer;
    @FXML
    private CopilotPanel copilot;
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
    private double rightWidth = 380;
    // Bottom Panel
    private Node bottomPanel;
    // Status Bar
    @FXML
    private HBox bottomBarContent;
    @FXML
    private ProgressNotificationCenter progressCenter;
    @FXML
    private EditorArea tabPane;

    // Kept, because a method reference is a new object every time and could not be removed again
    private final BiConsumer<File, EditorDestination<?>> openEditorListener = this::openEditor;
    private final BiConsumer<File, String> forceOpenEditorListener = this::forceOpenEditor;
    private final Consumer<Boolean> closeSidePanelListener = this::closeCurrentSidePanel;
    private final Consumer<String> handbookListener = this::openHandbook;
    private final Consumer<List<File>> filesChangedListener =
            files -> Platform.runLater(() -> {
                projectExplorer.filesChanged(files);
                tabPane.filesChanged(files);
                tabPane.recheck();
                if (gameFiles != null && gameFiles.isVisible()) gameFiles.search();
            });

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
        Instance.addOpenEditorListener(openEditorListener);
        Instance.addForceOpenEditorListener(forceOpenEditorListener);
        Instance.addCloseSidePanelListener(closeSidePanelListener);
        Instance.addFilesChangedListener(filesChangedListener);
        Instance.addHandbookListener(handbookListener);
        // Initialize UI
        projectExplorer.setRootDirectory(Instance.project.data());
        projectExplorer.setContextMenuSupplier(this::createProjectExplorerContextMenu);
        projectExplorer.setOnFileDoubleClicked(this::openFile);
        projectExplorerButton.setSelected(projectExplorer.isVisible());
        leftPanel = projectExplorer;
        SplitPane.setResizableWithParent(projectExplorer, false);
        Platform.runLater(this::placeDividers);
        setUpMenus();
        // Notification Center
        NotificationCenter notificationCenter = NotificationManager.getInstance().getNotificationCenter();
        centerStackPane.getChildren().add(notificationCenter);
        SidebarItem notificationItem = NotificationManager.getInstance().getSideBarItem();
        notificationItem.button().setOnAction(e ->
                openRightPanel(notificationItem.button(), notificationItem.content()));
        mainRightSidebar.getChildren().addFirst(notificationItem.button());
        // Problems of the mod
        problems = new ProblemService();
        problems.resultProperty().addListener((obs, old, result) -> showProblemCount(result));
        showProblemCount(problems.resultProperty().get());
        // Copilot
        AgentHub.open(tabPane, new EditorServices(runBar, problems));
        String problem = AgentHub.applySettings();
        if (problem != null) log.warning("The agent interface is not available: " + problem);
        copilot = new CopilotPanel();
        copilot.setVisible(false);
        copilot.setOnCollapse(() -> openRightPanel(copilotButton, copilot));
        copilot.setOnOpenSettings(() -> openSettings(ProgramSettingsWindow.Page.COPILOT));
        showCopilotButton();
        // System Monitor
        systemMonitor = new SystemMonitorComponent();
        systemMonitor.setVisible(false);
        // Tab Pane
        tabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            copilot.updateContext();
            closeEditorPanels();
            if (newVal instanceof EditorTab tab) {
                addSidePanels(tab.getEditor());
                addBottomBarContent(tab.getEditor());
                if (tab.getEditor() != null) tab.getEditor().shown();
            } else {
                removeEditorButtons();
                bottomBarContent.getChildren().clear();
            }
        });
        stage.setOnCloseRequest(event -> {
            if (!tabPane.confirmCloseAll()) event.consume();
        });
        setOnCloseEvent(event -> {
            Instance.removeOpenEditorListener(openEditorListener);
            Instance.removeForceOpenEditorListener(forceOpenEditorListener);
            Instance.removeCloseSidePanelListener(closeSidePanelListener);
            Instance.removeFilesChangedListener(filesChangedListener);
            Instance.removeHandbookListener(handbookListener);
            if (handbookWindow != null) handbookWindow.close();
            AgentHub.close();
            problems.close();
            IconManager.clearCache();
            systemMonitor.dispose();
            if (terminalConsole != null) terminalConsole.dispose();
            tabPane.closeAll();
            if (Instance.fileWatcher != null)
                Instance.fileWatcher.stop();
        });
    }

    private void closeCurrentSidePanel(Boolean side) {
        Node panel = side == SidebarItem.LEFT ? leftPanel : rightPanel;
        if (editorSidebarItems.values().stream().anyMatch(item -> item.content() == panel)) setPanel(side, null, null);
    }

    /** A panel belongs to the editor it came with. */
    private void closeEditorPanels() {
        for (SidebarItem item : List.copyOf(editorSidebarItems.values())) {
            if (item.content() == bottomPanel) openBottomPanel(item.button(), item.content());
            else if (item.content() == leftPanel || item.content() == rightPanel) setPanel(item.side(), null, null);
        }
    }

    private void showCopilotButton() {
        boolean enabled = settings.getGlobal().getBool(ProgramSettings.KEY_ENABLE_AI);
        copilotButton.setVisible(enabled);
        copilotButton.setManaged(enabled);
        if (!enabled && rightPanel == copilot) setPanel(SidebarItem.RIGHT, null, null);
    }

    // --------
    // Menus --
    // --------

    private void setUpMenus() {
        scenicViewItem.setVisible(Logger.isPrinted(LoggingType.DEBUG));
        recentMenu.getItems().clear();
        for (String path : ProjectWindows.recent()) {
            if (path.equals(Instance.project.path())) continue;
            MenuItem item = new MenuItem(new File(path).getName());
            item.setMnemonicParsing(false);
            item.setOnAction(e -> switchTo(path));
            recentMenu.getItems().add(item);
        }
        recentMenu.setDisable(recentMenu.getItems().isEmpty());
        emptyHint.setEditorArea(tabPane);
        editMenu.setOnShowing(e -> {
            Editor editor = tabPane.currentEditor();
            undoItem.setDisable(editor == null || !editor.canUndo());
            redoItem.setDisable(editor == null || !editor.canRedo());
            findItem.setDisable(editor == null || !editor.canFind(false));
            replaceItem.setDisable(editor == null || !editor.canFind(true));
        });
        // Otherwise the shortcuts shown there would only work once the menu was open
        editMenu.setOnHidden(e -> List.of(undoItem, redoItem, findItem, replaceItem).forEach(i -> i.setDisable(false)));
    }

    /** Opens another mod in place of this one. */
    private void switchTo(String path) {
        if (!tabPane.confirmCloseAll()) return;
        // The old window has to let go of everything before the new one takes over
        Platform.setImplicitExit(false);
        stage.hide();
        try {
            ProjectWindows.open(path);
        } finally {
            Platform.setImplicitExit(true);
        }
    }

    @FXML
    private void openProject() {
        String folder = ProjectWindows.chooseFolder(stage);
        if (folder != null) switchTo(folder);
    }

    @FXML
    private void closeProject() {
        if (!tabPane.confirmCloseAll()) return;
        settings.getGlobal().set(ProgramSettings.KEY_LAST_OPEN_PROJECT, null);
        settings.getGlobal().save();
        ProjectWindows.showChooser();
        stage.hide();
    }

    @FXML
    private void saveFile() {
        tabPane.saveCurrentFile();
    }

    @FXML
    private void saveAll() {
        tabPane.saveAll();
    }

    @FXML
    private void undo() {
        Editor editor = tabPane.currentEditor();
        if (editor != null) editor.undo();
    }

    @FXML
    private void redo() {
        Editor editor = tabPane.currentEditor();
        if (editor != null) editor.redo();
    }

    @FXML
    private void find() {
        Editor editor = tabPane.currentEditor();
        if (editor != null) editor.find(false);
    }

    @FXML
    private void replace() {
        Editor editor = tabPane.currentEditor();
        if (editor != null) editor.find(true);
    }

    @FXML
    private void toggleDocs() {
        if (docsPanel == null) docsPanel = new HandbookView(id -> {
            if (rightPanel == docsPanel) toggleDocs();
            handbookWindow = HandbookWindow.open(id);
        });
        setPanel(SidebarItem.RIGHT, docsButton, docsPanel);
    }

    /** Looks up the selected word. */
    @FXML
    private void showDocs() {
        Editor editor = tabPane.currentEditor();
        String word = editor == null || editor.codeArea() == null ? "" : editor.codeArea().getSelectedText();
        if (rightPanel == null || rightPanel != docsPanel) toggleDocs();
        docsPanel.search(word.contains("\n") ? "" : word);
    }

    /** Shows a page of the handbook, in its window if that is open. */
    private void openHandbook(String id) {
        if (handbookWindow != null && handbookWindow.show(id)) return;
        if (docsPanel == null || rightPanel != docsPanel) toggleDocs();
        docsPanel.open(id);
    }

    @FXML
    private void showAbout() {
        new DialogBuilder()
                .setAlertType(Alert.AlertType.INFORMATION)
                .setTitle(bundle.getString("about.title"))
                .setHeaderText("Units Editor " + Globals.VERSION)
                .setContentText(bundle.getString("about.text"))
                .build().showAndWait();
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
        }
    }

    private void openEditor(File file, EditorDestination<?> destination) {
        openFile(file);
        EditorTab tab = tabPane.getOpenTabs().get(file);
        if (tab != null) tab.getEditor().gotoDestination(destination);
    }

    /** The bars also hold buttons that belong to the window. */
    private void removeEditorButtons() {
        for (VBox bar : List.of(leftSidebar, rightSidebar, leftSidebarBottom, rightSidebarBottom)) {
            bar.getChildren().removeAll(editorSidebarItems.keySet());
        }
        editorSidebarItems.clear();
    }

    private void addSidePanels(Editor editor) {
        removeEditorButtons();
        for (SidebarItem item : editor.sidebarItems()) {
            ToggleButton b = item.button();
            if (b.getTooltip() == null) {
                b.setTooltip(new Tooltip(editor.getCurrentFile().getName()));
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
        settingsButton.setTooltip(new Tooltip(bundle.getString("menu.file.program_settings")));
        settingsButton.setOnAction(this::openProgramSettings);

        runBar = new RunBar(Instance.project, tabPane::saveAll);

        Region spacer20px = new Region();
        spacer20px.setPrefWidth(20);

        return new Node[]{
                menuBar,
                spacer,
                runBar,
                spacer20px,
                settingsButton
        };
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
    private void toggleGameFiles() {
        if (gameFiles == null) {
            gameFiles = new GameFilesPanel();
            SplitPane.setResizableWithParent(gameFiles, false);
        }
        setPanel(SidebarItem.LEFT, gameFilesButton, gameFiles);
        if (leftPanel == gameFiles) gameFiles.focusQuery();
    }

    @FXML
    private void toggleCopilot() {
        setPanel(SidebarItem.RIGHT, copilotButton, copilot);
    }

    @FXML
    private void toggleMonitor() {
        setPanel(SidebarItem.RIGHT, monitorButton, systemMonitor);
    }

    @FXML
    private void toggleTerminal() {
        if (terminalConsole == null) {
            terminalConsole = new TerminalConsole();
        }
        openBottomPanel(terminalButton, terminalConsole);
    }

    @FXML
    private void toggleProblems() {
        if (problemsPanel == null) problemsPanel = new ProblemsPanel(problems);
        openBottomPanel(problemsButton, problemsPanel);
    }

    private void showProblemCount(ProblemService.Result result) {
        ResourceBundle docs = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
                Language.getLocale(), getClass().getClassLoader());
        problemsStatus.setVisible(result.problems() != null);
        if (result.problems() == null) return;
        long errors = result.problems().stream().filter(p -> p.severity() == Severity.ERROR).count();
        long warnings = result.problems().stream().filter(p -> p.severity() == Severity.WARNING).count();
        List<String> parts = new ArrayList<>();
        if (errors > 0) parts.add(docs.getString("problems.errors").formatted(errors));
        if (warnings > 0) parts.add(docs.getString("problems.warnings").formatted(warnings));
        problemsStatus.setText(docs.getString("problems.status").formatted(parts.isEmpty()
                ? docs.getString("problems.status.none") : String.join(", ", parts)));
        problemsStatus.setTooltip(new Tooltip(docs.getString("problems.status.tooltip")));
        problemsStatus.getStyleClass().removeAll("status-error", "status-warning", "status-ok");
        problemsStatus.getStyleClass().add(errors > 0 ? "status-error" : warnings > 0 ? "status-warning" : "status-ok");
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

    private void openLeftPanel(ToggleButton trigger, Node content) {
        setPanel(SidebarItem.LEFT, trigger, content);
    }

    private void openRightPanel(ToggleButton trigger, Node content) {
        setPanel(SidebarItem.RIGHT, trigger, content);
    }

    /**
     * Shows a panel at a side in place of the one that is there, or hides it if it is shown already.
     *
     * @param trigger the button the panel belongs to
     * @param content the panel, null for none
     */
    private void setPanel(boolean side, ToggleButton trigger, Node content) {
        boolean left = side == SidebarItem.LEFT;
        Node old = left ? leftPanel : rightPanel;
        Node next = old == content ? null : content;
        // Remember what the user chose
        if (leftPanel != null && leftPanel.getLayoutBounds().getWidth() > 0) leftWidth = leftPanel.getLayoutBounds().getWidth();
        if (rightPanel != null && rightPanel.getLayoutBounds().getWidth() > 0) rightWidth = rightPanel.getLayoutBounds().getWidth();
        if (old != null) {
            main.getItems().remove(old);
            old.setVisible(false);
        }
        if (next != null) {
            next.setVisible(true);
            SplitPane.setResizableWithParent(next, false);
            if (left) main.getItems().addFirst(next);
            else main.getItems().addLast(next);
        }
        if (left) leftPanel = next;
        else rightPanel = next;
        placeDividers();
        // The split pane moves its dividers itself when it lays the new panel out
        Platform.runLater(this::placeDividers);

        List<Node> buttons = new ArrayList<>((left ? projectExplorerButton : copilotButton).getParent()
                .getChildrenUnmodifiable());
        buttons.addAll((left ? leftSidebar : rightSidebar).getChildren());
        for (Node node : buttons) {
            if (node instanceof ToggleButton button) button.setSelected(button == trigger && next != null);
        }
    }

    private void placeDividers() {
        double width = main.getWidth();
        if (width <= 0) return;
        if (leftPanel != null) main.setDividerPosition(0, leftWidth / width);
        if (rightPanel != null) main.setDividerPosition(main.getDividers().size() - 1, 1 - rightWidth / width);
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
        openSettings(ProgramSettingsWindow.Page.GENERAL);
    }

    private void openSettings(ProgramSettingsWindow.Page page) {
        ProgramSettingsWindow.open(page, () -> {
            showCopilotButton();
            copilot.updateModel();
            problems.later();
            tabPane.recheck();
        });
    }

    @FXML
    private void closeProgram() {
        if (tabPane.confirmCloseAll()) hideWindow();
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
        TreeItem<ProjectExplorer.FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
        if (selected == null) return menu;
        File file = selected.getValue().file();
        if (file.isFile()) menu.getItems().add(menuItem("explorer.open", () -> openFile(file)));
        menu.getItems().add(menuItem("explorer.reveal", () -> ProjectExplorer.revealInExplorer(file)));
        if (file.equals(Instance.project.data())) {
            menu.getItems().add(menuItem("explorer.settings", () -> openSettings(ProgramSettingsWindow.Page.PROJECT)));
        }
        return menu;
    }

    private MenuItem menuItem(String key, Runnable action) {
        MenuItem item = new MenuItem(bundle.getString(key));
        item.setOnAction(e -> action.run());
        return item;
    }

    private void openFile(File file) {
        // The tab that comes to the front brings its panels with it
        if (file.isFile()) tabPane.openFile(file);
    }
}
