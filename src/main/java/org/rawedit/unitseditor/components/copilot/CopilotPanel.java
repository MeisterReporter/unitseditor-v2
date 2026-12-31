package org.rawedit.unitseditor.components.copilot;

import org.rawedit.unitseditor.agent.AgentLock;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.json.JSONObject;
import org.rawedit.ai.agent.Assistant;
import org.rawedit.ai.agent.AssistantPrompt;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.chat.ChatStorage;
import org.rawedit.ai.llm.ChatModel;
import org.rawedit.ai.llm.ChatModels;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.AgentHub;
import org.rawedit.unitseditor.agent.AgentTool;
import org.rawedit.unitseditor.agent.ProjectTools;
import org.rawedit.unitseditor.agent.ToolBox;
import org.rawedit.unitseditor.agent.Workspace;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;

/**
 * The conversation with the Copilot.
 */
public class CopilotPanel extends BorderPane {

    private static final Logger log = Logger.getClientInstance();
    private static final String CSS = "/org/rawedit/unitseditor/assets/css/copilot.css";
    private static final String ICONS = "/org/rawedit/unitseditor/assets/icons/";

    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/copilot",
            Language.getLocale(), CopilotPanel.class.getClassLoader());
    private final SettingsManager settings = SettingsManager.getInstance();
    private final ChatStorage storage = settings.getProject(ChatStorage.class);

    private final Label title = new Label();
    private final Label modelName = new Label();
    private final VBox messages = new VBox();
    private final ScrollPane scroll = new ScrollPane(messages);
    private final TextArea input = new TextArea();
    private final CheckBox withFile = new CheckBox();
    private final Button send = new Button();
    private final VBox composer;
    private Runnable onCollapse = () -> {
    };
    private Runnable onOpenSettings = () -> {
    };

    private Chat chat;
    private Run running;
    private boolean followsEnd = true;

    public CopilotPanel() {
        getStylesheets().add(getClass().getResource(CSS).toExternalForm());
        getStyleClass().add("copilot");
        setMinWidth(320);
        setPrefWidth(420);

        title.getStyleClass().add("copilot-title");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        HBox header = new HBox(4, title,
                iconButton("add.svg", "copilot.new", this::newChat),
                iconButton("history.svg", "copilot.history", this::showHistory),
                iconButton("close.svg", "copilot.close", () -> onCollapse.run()));
        header.getStyleClass().add("copilot-header");
        setTop(header);

        messages.getStyleClass().add("copilot-messages");
        scroll.getStyleClass().add("copilot-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        // Follow the answer, but not against the user who reads further up
        messages.heightProperty().addListener((obs, old, height) -> {
            if (followsEnd) Platform.runLater(() -> scroll.setVvalue(scroll.getVmax()));
        });
        scroll.setOnScroll(e -> followsEnd = scroll.getVvalue() > 0.98 && e.getDeltaY() <= 0);

        input.setPromptText(bundle.getString("copilot.prompt"));
        input.setWrapText(true);
        input.setPrefRowCount(3);
        input.getStyleClass().add("copilot-input");
        input.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER) return;
            e.consume();
            if (e.isShiftDown()) input.replaceSelection("\n");
            else if (running == null) send();
        });
        withFile.setSelected(true);
        withFile.setMnemonicParsing(false);
        withFile.getStyleClass().add("copilot-context");
        withFile.setTooltip(new Tooltip(bundle.getString("copilot.context.tooltip")));
        withFile.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(withFile, Priority.ALWAYS);
        modelName.getStyleClass().add("copilot-model");
        send.getStyleClass().add("icon-button");
        send.setOnAction(e -> {
            if (running == null) send();
            else running.stop();
        });
        HBox actions = new HBox(8, withFile, modelName, send);
        actions.setAlignment(Pos.CENTER_LEFT);
        composer = new VBox(6, input, actions);
        composer.getStyleClass().add("copilot-composer");
        setBottom(composer);

        updateSendButton();
        updateModel();
        newChat();
        // The file name in the check box follows the editor
        visibleProperty().addListener((obs, old, visible) -> {
            if (visible) updateContext();
        });
        input.focusedProperty().addListener((obs, old, focused) -> updateContext());
    }

    private Button iconButton(String icon, String key, Runnable action) {
        Button button = new Button();
        button.getStyleClass().add("icon-button");
        button.setGraphic(icon(icon, 18));
        button.setTooltip(new Tooltip(bundle.getString(key)));
        button.setAccessibleText(bundle.getString(key));
        button.setOnAction(e -> action.run());
        return button;
    }

    private static SvgImageView icon(String name, double size) {
        SvgImageView image = new SvgImageView();
        image.setPath(ICONS + name);
        image.setFitWidth(size);
        image.setFitHeight(size);
        return image;
    }

    public void setOnCollapse(Runnable action) {
        onCollapse = action;
    }

    public void setOnOpenSettings(Runnable action) {
        onOpenSettings = action;
    }

    /** Called when the settings have changed. */
    public void updateModel() {
        ChatModel model = ChatModels.of(settings.getGlobal());
        modelName.setText(model == null ? bundle.getString("copilot.no_model") : model.name());
        if (chat != null && chat.messages.isEmpty() && running == null) showEmpty();
    }

    /** Called when another editor comes to the front. */
    public void updateContext() {
        Workspace workspace = AgentHub.workspace();
        File file = workspace == null ? null : workspace.current();
        withFile.setDisable(file == null);
        withFile.setText(file == null ? bundle.getString("copilot.context.none") : file.getName());
    }

    private void updateSendButton() {
        send.setGraphic(icon(running == null ? "send.svg" : "stop.svg", 22));
        send.setTooltip(new Tooltip(bundle.getString(running == null ? "copilot.send" : "copilot.stop")));
    }

    // --------
    // Chats --
    // --------

    private void newChat() {
        if (running != null) running.stop();
        chat = Chat.createNewChat(bundle.getString("copilot.new"));
        title.setText(bundle.getString("copilot"));
        showConversation();
        showEmpty();
        input.requestFocus();
    }

    private void showConversation() {
        setCenter(scroll);
        setBottom(composer);
        followsEnd = true;
    }

    /** Before the first message: what to ask, or how to set up a model. */
    private void showEmpty() {
        messages.getChildren().clear();
        VBox box = new VBox(10);
        box.getStyleClass().add("copilot-empty");
        if (ChatModels.of(settings.getGlobal()) == null) {
            Label text = new Label(bundle.getString("copilot.setup"));
            text.setWrapText(true);
            Button open = new Button(bundle.getString("copilot.setup.button"));
            open.getStyleClass().add("accent");
            open.setDefaultButton(true);
            open.setOnAction(e -> onOpenSettings.run());
            box.getChildren().addAll(text, open);
        } else {
            Label text = new Label(bundle.getString("copilot.empty"));
            text.setWrapText(true);
            box.getChildren().add(text);
            for (int i = 1; i <= 4; i++) {
                String example = bundle.getString("copilot.example." + i);
                Button button = new Button(example);
                button.setWrapText(true);
                button.setMaxWidth(Double.MAX_VALUE);
                button.getStyleClass().add("copilot-example");
                button.setOnAction(e -> {
                    input.setText(example);
                    input.requestFocus();
                    input.end();
                });
                box.getChildren().add(button);
            }
        }
        messages.getChildren().add(box);
    }

    private void showHistory() {
        if (running != null) running.stop();
        title.setText(bundle.getString("copilot.history"));
        TextField search = new TextField();
        search.setPromptText(bundle.getString("copilot.history.search"));
        VBox list = new VBox(2);
        Runnable fill = () -> {
            list.getChildren().clear();
            String wanted = search.getText().toLowerCase(Locale.ROOT);
            List<Chat> chats = new ArrayList<>(storage.getChats());
            java.util.Collections.reverse(chats);
            for (Chat c : chats) {
                // Version 2.0 stored internal conversations of its agent as well
                if (c.name == null || c.name.startsWith("agent") || c.messages.isEmpty()) continue;
                if (!c.name.toLowerCase(Locale.ROOT).contains(wanted)) continue;
                list.getChildren().add(historyRow(c));
            }
            if (list.getChildren().isEmpty()) {
                Label none = new Label(bundle.getString("copilot.history.empty"));
                none.getStyleClass().add("copilot-hint");
                list.getChildren().add(none);
            }
        };
        search.textProperty().addListener((obs, old, text) -> fill.run());
        fill.run();
        ScrollPane pane = new ScrollPane(list);
        pane.setFitToWidth(true);
        pane.getStyleClass().add("copilot-scroll");
        VBox.setVgrow(pane, Priority.ALWAYS);
        VBox box = new VBox(8, search, pane);
        box.getStyleClass().add("copilot-history");
        setCenter(box);
        setBottom(null);
        search.requestFocus();
    }

    private Node historyRow(Chat c) {
        Button open = new Button(c.name);
        open.setMnemonicParsing(false);
        open.getStyleClass().add("copilot-example");
        open.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(open, Priority.ALWAYS);
        open.setOnAction(e -> open(c));
        HBox row = new HBox(4, open);
        Button delete = iconButton("delete.svg", "copilot.history.delete", () -> {
            storage.getChats().stream().filter(s -> s.uuid.equals(c.uuid)).findFirst().ifPresent(storage::removeChat);
            storage.save();
            ((VBox) row.getParent()).getChildren().remove(row);
        });
        row.getChildren().add(delete);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void open(Chat c) {
        chat = c;
        title.setText(c.name);
        messages.getChildren().clear();
        Steps steps = null;
        for (ChatMessage m : c.messages) {
            switch (m.role) {
                case USER -> {
                    addUser(m.message);
                    steps = null;
                }
                case ASSISTANT -> {
                    if (m.message != null && !m.message.isBlank()) {
                        messages.getChildren().add(answer(m.message));
                        steps = null;
                    }
                    for (ChatModel.Call call : m.modelCalls()) {
                        if (steps == null) messages.getChildren().add(steps = new Steps());
                        steps.add(call).done(true, null);
                    }
                }
                default -> {
                }
            }
        }
        showConversation();
    }

    private void store() {
        List<Chat> chats = storage.getChats();
        chats.stream().filter(s -> s.uuid.equals(chat.uuid)).findFirst().ifPresent(storage::removeChat);
        storage.addChat(chat);
        storage.save();
    }

    // -----------
    // Messages --
    // -----------

    private void addUser(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("copilot-user");
        HBox row = new HBox(label);
        row.setAlignment(Pos.CENTER_RIGHT);
        row.getStyleClass().add("copilot-user-row");
        messages.getChildren().add(row);
    }

    private MarkdownView answer(String text) {
        MarkdownView view = new MarkdownView(text);
        view.getStyleClass().add("copilot-answer");
        return view;
    }

    private void send() {
        String request = input.getText().strip();
        if (request.isEmpty()) return;
        ToolBox tools = AgentHub.tools();
        ProgramSettings global = settings.getGlobal();
        ChatModel model = ChatModels.of(global);
        if (model == null || tools == null) {
            showEmpty();
            return;
        }
        if (chat.messages.isEmpty()) {
            messages.getChildren().clear();
            chat.name = Chat.titleOf(request);
            title.setText(chat.name);
        }
        input.clear();
        addUser(request);
        followsEnd = true;
        running = new Run(model, tools, request, situation());
        updateSendButton();
        running.start();
    }

    /** What the user is looking at. */
    private String situation() {
        String mod = "Mod: " + Instance.project.name();
        Workspace workspace = AgentHub.workspace();
        if (workspace == null || !withFile.isSelected()) return mod;
        return (mod + "\n" + ProjectTools.situation(workspace)).strip();
    }

    /**
     * One request from sending it to the complete answer.
     */
    private final class Run implements Assistant.Observer {

        private final Assistant assistant;
        private final String request;
        private final String context;
        private final List<ChatModel.Message> history = new ArrayList<>();
        private final int stored;
        private final HBox waiting = new HBox(8);
        private final Label waitingText = new Label(bundle.getString("copilot.thinking"));
        private final StringBuffer text = new StringBuffer();
        private volatile boolean textChanged;
        private volatile CompletableFuture<Boolean> question;
        private MarkdownView current;
        private Steps steps;
        // Tokens arrive faster than it makes sense to draw them
        private final AnimationTimer painter = new AnimationTimer() {
            private long last;

            @Override
            public void handle(long now) {
                if (!textChanged || now - last < 80_000_000) return;
                last = now;
                paint();
            }
        };

        private Run(ChatModel model, ToolBox tools, String request, String context) {
            ProgramSettings global = settings.getGlobal();
            this.assistant = new Assistant(model, tools, AssistantPrompt.TEXT,
                    global.getInt(ProgramSettings.KEY_AI_MAX_TOOL_CALLS),
                    global.getBool(ProgramSettings.KEY_AI_APPROVE_EDITS));
            this.request = request;
            this.context = context;
            for (ChatMessage m : chat.messages) history.add(m.toModel());
            this.stored = history.size();
            ProgressIndicator spinner = new ProgressIndicator();
            spinner.setPrefSize(14, 14);
            waiting.setAlignment(Pos.CENTER_LEFT);
            waiting.getStyleClass().add("copilot-hint");
            waiting.getChildren().addAll(spinner, waitingText);
        }

        void start() {
            messages.getChildren().add(waiting);
            painter.start();
            Chat target = chat;
            Thread thread = new Thread(() -> {
                String problem = null;
                try {
                    assistant.run(history, context, request, this);
                } catch (IOException e) {
                    problem = "Stopped".equals(e.getMessage()) || "Canceled".equals(e.getMessage())
                            ? bundle.getString("copilot.stopped") : e.getMessage();
                } catch (RuntimeException e) {
                    log.error(e);
                    problem = String.valueOf(e.getMessage());
                }
                String message = problem;
                Platform.runLater(() -> finish(target, message));
            }, "Copilot");
            thread.setDaemon(true);
            thread.start();
        }

        void stop() {
            assistant.stop();
            CompletableFuture<Boolean> open = question;
            if (open != null) open.complete(false);
        }

        private void finish(Chat target, String problem) {
            painter.stop();
            paint();
            messages.getChildren().remove(waiting);
            if (running == this) running = null;
            updateSendButton();
            if (problem != null) {
                Label label = new Label(problem);
                label.setWrapText(true);
                label.getStyleClass().add("copilot-problem");
                messages.getChildren().add(label);
                // An assistant's call without its result would make the next request invalid
                while (history.size() > stored + 1 && history.getLast().role() != ChatModel.Role.ASSISTANT
                        || history.size() > stored + 1 && !history.getLast().calls().isEmpty()) {
                    history.removeLast();
                }
                if (history.size() == stored + 1) {
                    history.add(ChatModel.Message.assistant("(" + problem + ")", List.of()));
                }
            }
            for (int i = stored; i < history.size(); i++) {
                target.messages.add(ChatMessage.of(history.get(i), i == stored ? request : null));
            }
            if (chat == target) store();
        }

        private void paint() {
            textChanged = false;
            String content = text.toString();
            if (content.isBlank()) return;
            if (current == null) {
                current = answer("");
                add(current);
                steps = null;
            }
            current.setMarkdown(content);
        }

        private void add(Node node) {
            int at = messages.getChildren().indexOf(waiting);
            messages.getChildren().add(at < 0 ? messages.getChildren().size() : at, node);
        }

        @Override
        public void onText(String delta) {
            text.append(delta);
            textChanged = true;
        }

        @Override
        public void onThinking(String delta) {
        }

        @Override
        public void onRoundEnd() {
            Platform.runLater(() -> {
                paint();
                current = null;
                text.setLength(0);
            });
        }

        @Override
        public void onDiscard() {
            Platform.runLater(() -> {
                if (current != null) messages.getChildren().remove(current);
                current = null;
                text.setLength(0);
                textChanged = false;
            });
        }

        @Override
        public void onToolStart(ChatModel.Call call, AgentTool tool) {
            Platform.runLater(() -> {
                if (steps == null) add(steps = new Steps());
                steps.add(call);
                waitingText.setText(bundle.getString("copilot.working"));
            });
        }

        @Override
        public void onToolEnd(ChatModel.Call call, AgentTool tool, ToolBox.Result result) {
            Platform.runLater(() -> {
                if (steps != null) steps.last().done(result.ok(), result.text());
                waitingText.setText(bundle.getString("copilot.thinking"));
            });
        }

        @Override
        public boolean approve(ChatModel.Call call, AgentTool tool) {
            CompletableFuture<Boolean> answer = new CompletableFuture<>();
            question = answer;
            Platform.runLater(() -> {
                Label text = new Label(describe(call) + "?");
                text.setWrapText(true);
                Button yes = new Button(bundle.getString("copilot.allow"));
                yes.getStyleClass().add("accent");
                Button no = new Button(bundle.getString("copilot.decline"));
                // Only the user may answer, not another agent
                VBox card = AgentLock.lock(new VBox(8, text));
                String content = call.arguments().optString("content");
                if (!content.isBlank()) {
                    TextArea preview = new TextArea(content);
                    preview.setEditable(false);
                    preview.setPrefRowCount(8);
                    card.getChildren().add(preview);
                }
                card.getChildren().add(new HBox(8, yes, no));
                card.getStyleClass().add("copilot-question");
                yes.setOnAction(e -> answer.complete(true));
                no.setOnAction(e -> answer.complete(false));
                answer.whenComplete((ok, error) -> Platform.runLater(() -> messages.getChildren().remove(card)));
                add(card);
            });
            boolean ok = answer.join();
            question = null;
            return ok;
        }
    }

    // --------
    // Steps --
    // --------

    private String describe(ChatModel.Call call) {
        JSONObject a = call.arguments();
        String subject = "";
        for (String key : new String[]{"object", "path", "query", "key", "configuration", "name"}) {
            if (!a.optString(key).isBlank()) {
                subject = a.optString(key);
                break;
            }
        }
        String detail = switch (call.name()) {
            case "set_tag" -> a.optString("tag") + " = " + a.optString("value");
            case "remove_tag" -> a.optString("tag");
            case "copy_object" -> a.optString("new_name");
            case "set_text" -> a.optString("value");
            default -> "";
        };
        try {
            return java.text.MessageFormat.format(bundle.getString("copilot.tool." + call.name()), subject, detail);
        } catch (MissingResourceException e) {
            return call.name() + " " + subject;
        }
    }

    /** What the Copilot did between two texts, one line each. */
    private final class Steps extends VBox {

        private Step last;

        private Steps() {
            getStyleClass().add("copilot-steps");
        }

        Step add(ChatModel.Call call) {
            last = new Step(call);
            getChildren().add(last);
            return last;
        }

        Step last() {
            return last;
        }
    }

    private final class Step extends VBox {

        private final Label state = new Label("…");
        private final Hyperlink text;
        private final Label detail = new Label();

        private Step(ChatModel.Call call) {
            text = new Hyperlink(describe(call));
            text.setMnemonicParsing(false);
            text.getStyleClass().add("copilot-step");
            text.setWrapText(true);
            text.setOnAction(e -> {
                text.setVisited(false);
                boolean show = !detail.isVisible() && !detail.getText().isEmpty();
                detail.setVisible(show);
                detail.setManaged(show);
            });
            state.setMinWidth(Region.USE_PREF_SIZE);
            state.getStyleClass().add("copilot-step-state");
            detail.setWrapText(true);
            detail.setVisible(false);
            detail.setManaged(false);
            detail.getStyleClass().add("copilot-step-detail");
            HBox row = new HBox(6, state, text);
            row.setAlignment(Pos.TOP_LEFT);
            getChildren().addAll(row, detail);
        }

        void done(boolean ok, String result) {
            state.setText(ok ? "✓" : "✗");
            state.getStyleClass().add(ok ? "ok" : "failed");
            if (result != null) detail.setText(result.length() > 2500 ? result.substring(0, 2500) + "…" : result);
        }
    }
}
