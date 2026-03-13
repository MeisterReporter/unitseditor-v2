package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.Blend;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.ColorInput;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.web.WebView;
import org.jetbrains.annotations.NotNull;
import org.rawedit.ai.agent.AgentCallback;
import org.rawedit.ai.agent.CopilotAgent;
import org.rawedit.ai.agent.ToolCall;
import org.rawedit.ai.agent.tools.FileReadTool;
import org.rawedit.ai.agent.tools.FileSearchTool;
import org.rawedit.ai.agent.tools.UnitFindTool;
import org.rawedit.ai.agent.tools.UnitGetAttributeTool;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.chat.ChatStorage;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.ai.llm.LanguageModelFactory;
import org.rawedit.ai.agent.tools.DocsLookupTool;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.FXUtil;

import java.io.IOException;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * A comprehensive chat/copilot UI component that provides a complete messaging interface for displaying chat history,
 * messages, and file attachments.
 *
 * <p>This component extends {@link BorderPane} and is designed to integrate seamlessly
 * with JavaFX applications. It supports both a chat view for active conversations and a history view for browsing
 * previous chat sessions.</p>
 *
 * <p><strong>Features:</strong></p>
 * <ul>
 *   <li>Chat history management with unread indicators and active chat highlighting</li>
 *   <li>Message display with sender information and timestamps</li>
 *   <li>Support for file attachments within messages</li>
 *   <li>Search functionality for chat history</li>
 *   <li>Auto-scrolling message container to keep latest messages visible</li>
 *   <li>Customizable event handlers for user interactions</li>
 * </ul>
 *
 * <p><strong>Layout Structure:</strong></p>
 * The component uses a {@link StackPane} to switch between two main views:
 * <ol>
 *   <li><strong>Chat View:</strong> Displays active messages and input area</li>
 *   <li><strong>History View:</strong> Displays list of previous chat sessions</li>
 * </ol>
 *
 * <p><strong>UI State Management:</strong></p>
 * The component uses JavaFX {@link ObjectProperty} instances to manage state
 * and trigger callbacks for various user actions, allowing for loose coupling
 * between the UI and application logic.</p>
 * <p>
 * TODO: Warn User about wrong AI Models (e.g. Mistral, 3B Models)
 *
 * @author Meister Reporter
 * @version 2.5
 */
public class Copilot extends StackPane {

    private static final Logger log = Logger.getClientInstance();

    private static final String CUSTOM_CSS = "/org/rawedit/unitseditor/assets/css/message.css";
    private static final String IS_WEBVIEW_SCROLLABLE_JS = """
            (function() {
                var el = document.documentElement;
                var max = el.scrollHeight - el.clientHeight;
                return max > 0 && document.body.scrollTop > 0 && document.body.scrollTop < max;
            })()
            """;

    /**
     * Observable property for the current chat name. This property is displayed in the chat name label and can be bound
     * to model properties.
     */
    private final ObjectProperty<String> chatName = new SimpleObjectProperty<>(this, "chatName", "Chat");

    /**
     * Callback handler invoked when the user requests to view chat history. The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onShowChatHistory = new SimpleObjectProperty<>(this,
            "onShowChatHistory");

    /**
     * Callback handler invoked when the user creates a new chat conversation. The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onCreateNewChat = new SimpleObjectProperty<>(this,
            "onCreateNewChat");

    /**
     * Callback handler invoked when the user sends a message. The consumer receives the message text as parameter.
     */
    private final ObjectProperty<Consumer<String>> onSendMessage = new SimpleObjectProperty<>(this,
            "onSendMessage");

    /**
     * Callback handler invoked when the user attempts to attach a file. The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onAttachFile = new SimpleObjectProperty<>(this,
            "onAttachFile");

    private Runnable onCollapseClicked;

    @FXML
    private Label chatNameLabel;
    @FXML
    private Label modelName;
    @FXML
    private StackPane contentStackPane;
    @FXML
    private SplitPane chatViewPane;
    @FXML
    private VBox chatHistoryPane;
    @FXML
    private ScrollPane messagesScrollPane;
    @FXML
    private VBox messagesContainer;
    @FXML
    private TextArea messageInputArea;
    @FXML
    private Label attachmentStatusLabel;
    @FXML
    private TextField chatSearchField;
    @FXML
    private VBox chatHistoryContainer;
    @FXML
    private Button sendButton;

    private final SettingsManager settingsManager = SettingsManager.getInstance();
    private final ChatStorage chatStorage;

    private ResourceBundle bundle;

    private Chat currentChat;
    private CopilotAgent agent;
    private LanguageModel model;

    private boolean indeterminate;
    private String intermediateMessage = "";
    private HBox intermediateMessageBox;

    /**
     * Constructs a new Copilot component. Loads the FXML layout and initializes all UI components and event handlers.
     */
    public Copilot() {
        loadFXML();
        initialize();
        chatStorage = settingsManager.getProject(ChatStorage.class);
        updateLargeLanguageModel();
        if (currentChat == null) {
            showChatHistory();
        }
    }

    // -------------------------
    // Component Construction --
    // -------------------------

    /**
     * Loads the Copilot FXML layout file and applies it to this BorderPane. The FXML is loaded with language-specific
     * resource bundles.
     *
     * @throws RuntimeException if the FXML file cannot be found or loaded
     */
    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/copilot.fxml")
        );
        bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(bundle);
        loader.setController(this);

        try {
            StackPane root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            this.setMinWidth(350);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Copilot.fxml", e);
        }
    }

    /**
     * Initializes all UI components after FXML loading. Sets up property bindings, text wrapping, and auto-scroll
     * behavior for the message view.
     */
    private void initialize() {
        chatName.addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                chatNameLabel.setText(newVal);
            }
        });
        chatNameLabel.setText(chatName.get());

        messageInputArea.setWrapText(true);

        chatSearchField.textProperty().addListener((obs, oldVal, newVal) -> {
            showChatHistory(newVal);
        });
    }

    /**
     * Updates the large language model instance based on current settings.
     */
    public void updateLargeLanguageModel() {
        model = LanguageModelFactory.of(settingsManager.getGlobal());
        agent = new CopilotAgent.Builder(model)
                .maxToolCalls(settingsManager.getGlobal().getInt(ProgramSettings.KEY_AI_MAX_TOOL_CALLS))
                .registerTool(new DocsLookupTool(Instance.getKnowledgeBase()))
                .registerTool(new FileReadTool(Instance.project.data().toPath()))
                .registerTool(new FileSearchTool(Instance.project.data().toPath()))
                .registerTool(new UnitFindTool(Instance.project.data().toPath()))
                .registerTool(new UnitGetAttributeTool(Instance.project.data().toPath()))
                .build();
        agent.setChat(currentChat);

        modelName.setText(model.getName());
    }

    public void onCollapse() {
        if (onCollapseClicked != null)
            onCollapseClicked.run();
    }

    // ---------------
    // Chat History --
    // ---------------

    /**
     * Switches the UI to display the chat history view and triggers the {@code onShowChatHistory} callback if set.
     *
     * <p>This method hides the active chat view and makes the history view visible.</p>
     */
    public void showChatHistory() {
        showChatHistory("");
    }

    public void showChatHistory(String searchQuery) {
        chatViewPane.setVisible(false);
        chatViewPane.setManaged(false);
        chatHistoryPane.setVisible(true);
        chatHistoryPane.setManaged(true);

        if (onShowChatHistory.get() != null) {
            onShowChatHistory.get().accept(null);
        }

        // Show existing chat history from storage
        clearChatHistory();
        for (Chat chat : chatStorage.getChats()) {
            if (!chat.name.startsWith(CopilotAgent.AGENT_CHAT_PREFIX) &&
                    (searchQuery.isEmpty() || chat.name.contains(searchQuery))) {
                this.addChatHistoryItem(chat);
            }
        }

        setChatName(bundle.getString("copilot.history"));
    }

    /**
     * Switches the UI to display the active chat view, hiding the history view.
     *
     * <p>This method makes the chat view visible for active messaging.</p>
     */
    public void showChatView(Chat chat) {
        chatHistoryPane.setVisible(false);
        chatHistoryPane.setManaged(false);
        chatViewPane.setVisible(true);
        chatViewPane.setManaged(true);
        clearMessages();

        if (chat != null) {
            for (ChatMessage message : chat.messages) {
                if (message.role == ChatMessage.Role.USER) {
                    addSentMessage(message, "");
                } else {
                    addReceivedMessage("Copilot", message.message, "");
                }
            }

            setChatName(chat.name);
            currentChat = chat;
            agent.setChat(chat);
        }
    }

    /**
     * Adds a new chat history item to the history container.
     *
     * @param chat the Chat object representing the chat session to add
     */
    public void addChatHistoryItem(Chat chat) {
        VBox chatItem = createChatHistoryItem(chat.name,
                chat.messages.isEmpty() ? "..." : chat.messages.getLast().message, chat);
        chatItem.setOnMouseClicked(evt -> Platform.runLater(() -> showChatView(chat)));
        chatHistoryContainer.getChildren().add(chatItem);
    }

    /**
     * Clears all chat history items from the history container.
     */
    public void clearChatHistory() {
        chatHistoryContainer.getChildren().clear();
    }

    /**
     * Creates a styled VBox representing a single chat history item.
     *
     * <p>The returned component displays:</p>
     * <ul>
     *   <li>Chat name with optional unread badge</li>
     *   <li>Preview of the last message</li>
     *   <li>Timestamp of the last message</li>
     *   <li>Visual styling based on active/unread status</li>
     * </ul>
     *
     * @param chatName    the name of the chat session
     * @param lastMessage preview text of the last message
     *
     * @return a styled VBox component representing the chat history item
     */
    private VBox createChatHistoryItem(@NotNull String chatName, @NotNull String lastMessage, Chat chat) {
        VBox chatItem = new VBox();
        chatItem.setSpacing(4);
        chatItem.setPadding(new Insets(8, 10, 8, 10));
        chatItem.setStyle("-fx-background-radius: 6; -fx-cursor: hand;");
        chatItem.getStyleClass().addAll("button", "icon-button");

        HBox headerBox = new HBox();
        headerBox.setSpacing(8);
        headerBox.setAlignment(Pos.CENTER_LEFT);

        Label nameLabel = new Label(chatName);
        nameLabel.setStyle("-fx-text-fill: -color-text-primary;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button deleteButton = new Button();
        deleteButton.getStyleClass().add("icon-button");
        deleteButton.setTooltip(new Tooltip(bundle.getString("copilot.delete_chat")));
        SvgImageView deleteIcon = new SvgImageView();
        deleteIcon.setPath("/org/rawedit/unitseditor/assets/icons/delete.svg");
        deleteIcon.setFitWidth(20);
        deleteIcon.setFitHeight(20);
        deleteButton.setGraphic(deleteIcon);
        deleteButton.setOnAction(event -> {
            boolean b = chatStorage.removeChat(chat);
            if (!b) log.error("Failed to delete %s".formatted(chatName));
            showChatHistory();
            chatStorage.save();
        });

        Button renameButton = new Button();
        renameButton.getStyleClass().add("icon-button");
        renameButton.setTooltip(new Tooltip(bundle.getString("copilot.rename_chat")));
        SvgImageView renameIcon = new SvgImageView();
        renameIcon.setPath("/org/rawedit/unitseditor/assets/icons/border_color.svg");
        renameIcon.setFitWidth(20);
        renameIcon.setFitHeight(20);
        renameButton.setGraphic(renameIcon);
        renameButton.setOnAction(event -> {
            HBox renameBox = new HBox();
            TextField nameField = new TextField();
            HBox.setHgrow(nameField, Priority.ALWAYS);
            renameBox.setAlignment(Pos.CENTER_LEFT);
            renameBox.getChildren().add(nameField);
            Alert alert = new DialogBuilder()
                    .setTitle(bundle.getString("copilot.rename_chat"))
                    .setHeaderText(bundle.getString("copilot.rename_chat.description"))
                    .setContent(renameBox)
                    .build();
            alert.setWidth(350);
            alert.getButtonTypes().addAll(ButtonType.APPLY, ButtonType.CANCEL);
            alert.showAndWait().ifPresent(result -> {
                if (result == ButtonType.APPLY) {
                    String newName = nameField.getText();
                    chat.name = newName;
                    chatStorage.save();
                    nameLabel.setText(newName);
                }
            });
        });
        headerBox.getChildren().addAll(nameLabel, spacer, renameButton, deleteButton);

        String msg = lastMessage.length() > 50 ? lastMessage.substring(0, 50) + "..." : lastMessage;
        WebView messageView = FXUtil.createMarkdownComponent(msg, true);
        messageView.setMouseTransparent(true);
        messageView.setMaxHeight(24);

        chatItem.getChildren().addAll(headerBox, messageView);
        return chatItem;
    }

    // ----------------
    // Messages View --
    // ----------------

    /**
     * Adds a received message to the message container and scrolls to the bottom.
     *
     * @param userName  the name of the message sender
     * @param message   the message content
     * @param timestamp when the message was received
     */
    public void addReceivedMessage(@NotNull String userName, @NotNull String message, @NotNull String timestamp) {
        HBox messageBox = createReceivedMessageBox(userName, message, timestamp);
        messagesContainer.getChildren().add(messageBox);
        scrollToBottom();
    }

    /**
     * Adds a sent message to the message container and scrolls to the bottom.
     *
     * @param message   the message content
     * @param timestamp when the message was sent
     */
    public void addSentMessage(@NotNull ChatMessage message, @NotNull String timestamp) {
        HBox messageBox = createSentMessageBox(message, timestamp);
        messagesContainer.getChildren().add(messageBox);
        scrollToBottom();
    }

    /**
     * Adds a message with a file attachment to the message container and scrolls to the bottom.
     *
     * @param userName  the name of the message sender
     * @param message   the message content
     * @param fileName  the name of the attached file
     * @param fileSize  a human-readable file size string (e.g., "2.5 MB")
     * @param timestamp when the message was sent
     * @param isSent    true if this message was sent by the user, false if received
     */
    public void addMessageWithAttachment(@NotNull String userName, @NotNull ChatMessage message,
                                         @NotNull String fileName, @NotNull String fileSize,
                                         @NotNull String timestamp, boolean isSent) {
        HBox messageBox = createMessageWithAttachmentBox(userName, message, fileName, fileSize, timestamp, isSent);
        messagesContainer.getChildren().add(messageBox);
        scrollToBottom();
    }

    /**
     * Adds a loading message (received only) to the message container and scrolls to the bottom.
     *
     * @param userName the name of the message sender
     * @param message  the message content
     */
    public void addReceivedLoadingMessage(@NotNull String userName, @NotNull String message) {
        HBox messageBox = createReceivedLoadingMessageBox(userName, message);
        messagesContainer.getChildren().add(messageBox);
        scrollToBottom();
    }

    /**
     * Clears all messages from the message container.
     */
    public void clearMessages() {
        messagesContainer.getChildren().clear();
    }

    /**
     * Creates a styled HBox representing a received message with sender and timestamp information.
     * <p>
     * <pre>
     * messageBox
     * -> VBox: contentBox
     *    -> Label: userLabel
     *    -> WebView: messageLabel
     *    -> Label: timeLabel
     * -> Region:
     * </pre>
     *
     * @param userName  the name of the message sender
     * @param message   the message content
     * @param timestamp when the message was received
     *
     * @return a styled HBox component representing the received message
     */
    private HBox createReceivedMessageBox(@NotNull String userName, @NotNull String message,
                                          @NotNull String timestamp) {
        HBox messageBox = new HBox();
        messageBox.setSpacing(8);
        messageBox.setAlignment(javafx.geometry.Pos.TOP_LEFT);

        VBox contentBox = new VBox();
        contentBox.setSpacing(4);
        contentBox.setStyle("-fx-max-width: 600;");

        Label userLabel = new Label(userName);
        userLabel.setStyle("-fx-text-fill: -color-accent-blue; -fx-font-weight: bold; -fx-font-size: 12;");

        WebView messageLabel = FXUtil.createMarkdownComponent(message, true, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            Object result = messageLabel.getEngine().executeScript(IS_WEBVIEW_SCROLLABLE_JS);
            if (Boolean.FALSE.equals(result)) {
                messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
            }
        });
        messageLabel.getStyleClass().addAll("message-bubble", "received");

        Label timeLabel = new Label(timestamp);
        timeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");
        if (timestamp.isBlank()) {
            timeLabel.setVisible(false);
            timeLabel.setManaged(false);
        }

        contentBox.getChildren().addAll(userLabel, messageLabel, timeLabel);
        messageBox.getChildren().addAll(contentBox, new Region());
        HBox.setHgrow(messageBox.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);

        return messageBox;
    }

    /**
     * Creates a styled HBox representing a sent message with timestamp information.
     * <p>
     * <pre>
     * messageBox
     * -> Region:
     * -> VBox: contentBox
     *    -> Label: userLabel
     *    -> WebView: messageLabel
     *    -> Label: timeLabel
     * </pre>
     *
     * @param message   the message content
     * @param timestamp when the message was sent
     *
     * @return a styled HBox component representing the sent message
     */
    private HBox createSentMessageBox(@NotNull ChatMessage message, @NotNull String timestamp) {
        HBox messageBox = new HBox();
        messageBox.setSpacing(8);
        messageBox.setAlignment(javafx.geometry.Pos.TOP_RIGHT);

        Region spacer = new Region();
        messageBox.getChildren().add(spacer);
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);

        VBox contentBox = new VBox();
        contentBox.setSpacing(4);
        contentBox.setStyle("-fx-max-width: 600;");

        Label userLabel = new Label("You");
        userLabel.setStyle("-fx-text-fill: -color-success; -fx-font-weight: bold; -fx-font-size: 12;");

        WebView messageLabel = FXUtil.createMarkdownComponent(message.message, true, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            Object result = messageLabel.getEngine().executeScript(IS_WEBVIEW_SCROLLABLE_JS);
            if (Boolean.FALSE.equals(result)) {
                messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
            }
        });
        messageLabel.getStyleClass().addAll("message-bubble", "sent");

        Label timeLabel = new Label(timestamp);
        timeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");
        if (timestamp.isBlank()) {
            timeLabel.setVisible(false);
            timeLabel.setManaged(false);
        }

        contentBox.getChildren().addAll(userLabel, messageLabel, timeLabel, createContextActions(message));
        messageBox.getChildren().add(contentBox);

        return messageBox;
    }

    /**
     * Creates a styled HBox representing a message with a file attachment.
     *
     * <p>The component displays the message text followed by a file attachment box
     * showing the file icon, name, and size.</p>
     *
     * @param userName  the name of the message sender
     * @param message   the message content
     * @param fileName  the name of the attached file
     * @param fileSize  a human-readable file size string
     * @param timestamp when the message was sent
     * @param isSent    true if sent by user, false if received
     *
     * @return a styled HBox component representing the message with attachment
     */
    private HBox createMessageWithAttachmentBox(@NotNull String userName, @NotNull ChatMessage message,
                                                @NotNull String fileName, @NotNull String fileSize,
                                                @NotNull String timestamp, boolean isSent) {
        HBox messageBox = new HBox();
        messageBox.setSpacing(8);
        messageBox.setAlignment(isSent ? javafx.geometry.Pos.TOP_RIGHT : javafx.geometry.Pos.TOP_LEFT);

        if (isSent) {
            Region spacer = new Region();
            messageBox.getChildren().add(spacer);
            HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        }

        VBox contentBox = new VBox();
        contentBox.setSpacing(4);
        contentBox.setStyle("-fx-max-width: 600;");

        if (!isSent) {
            Label userLabel = new Label(userName);
            userLabel.setStyle("-fx-text-fill: -color-accent-blue; -fx-font-weight: bold; -fx-font-size: 12;");
            contentBox.getChildren().add(userLabel);
        }

        VBox attachmentContainer = new VBox();
        attachmentContainer.setSpacing(4);
        attachmentContainer.setStyle(
                "-fx-background-color: -color-panel-gray; -fx-padding: 8px 12px; -fx-background-radius: 8;");

        WebView messageLabel = FXUtil.createMarkdownComponent(message.message, true, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            Object result = messageLabel.getEngine().executeScript(IS_WEBVIEW_SCROLLABLE_JS);
            if (Boolean.FALSE.equals(result)) {
                messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
            }
        });
        messageLabel.getStyleClass().addAll("message-bubble", "sent");

        HBox fileBox = new HBox();
        fileBox.setSpacing(8);
        fileBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        fileBox.setStyle(
                "-fx-background-color: -color-base-dark; -fx-padding: 8px; -fx-background-radius: 4; -fx-border-color: -color-border-standard; -fx-border-width: 1;");

        Label iconLabel = new Label("📎");
        iconLabel.setStyle("-fx-font-size: 16;");

        VBox fileInfoBox = new VBox();
        fileInfoBox.setSpacing(2);

        Label fileNameLabel = new Label(fileName);
        fileNameLabel.setStyle("-fx-text-fill: -color-accent-blue; -fx-font-weight: bold; -fx-font-size: 12;");

        Label fileSizeLabel = new Label(fileSize);
        fileSizeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");

        fileInfoBox.getChildren().addAll(fileNameLabel, fileSizeLabel);
        fileBox.getChildren().addAll(iconLabel, fileInfoBox);
        HBox.setHgrow(fileInfoBox, javafx.scene.layout.Priority.ALWAYS);

        attachmentContainer.getChildren().addAll(messageLabel, fileBox);
        contentBox.getChildren().add(attachmentContainer);

        Label timeLabel = new Label(timestamp);
        timeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");
        contentBox.getChildren().add(timeLabel);
        if (timestamp.isBlank()) {
            timeLabel.setVisible(false);
            timeLabel.setManaged(false);
        }

        if (isSent) contentBox.getChildren().add(createContextActions(message));

        messageBox.getChildren().add(contentBox);
        if (!isSent) {
            Region spacer = new Region();
            messageBox.getChildren().add(spacer);
            HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        }

        return messageBox;
    }

    /**
     * Creates a styled HBox with a loading circle to indicate the message is still loading.
     * <p>
     * <pre>
     * messageBox
     * -> VBox: contentBox
     *    -> Label: userLabel
     *    -> HBox: loadingBox
     *       -> ProgressIndicator: loadingIndicator
     *       -> WebView: messageLabel
     *    -> Label: timeLabel
     * -> Region:
     * </pre>
     *
     * @param userName the name of the message sender
     * @param message  the message content
     *
     * @return a styled HBox component representing the received message
     */
    private HBox createReceivedLoadingMessageBox(@NotNull String userName, @NotNull String message) {
        HBox messageBox = new HBox();
        messageBox.setSpacing(8);
        messageBox.setAlignment(javafx.geometry.Pos.TOP_LEFT);

        VBox contentBox = new VBox();
        contentBox.setSpacing(4);
        contentBox.setStyle("-fx-max-width: 600;");

        Label userLabel = new Label(userName);
        userLabel.setStyle("-fx-text-fill: -color-accent-blue; -fx-font-weight: bold; -fx-font-size: 12;");

        HBox loadingBox = new HBox();
        loadingBox.setSpacing(4);
        loadingBox.setAlignment(Pos.CENTER_LEFT);
        ProgressIndicator loadingIndicator = new ProgressIndicator();
        loadingIndicator.setPrefWidth(32);
        loadingIndicator.setPrefHeight(32);
        loadingIndicator.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
        WebView messageLabel = FXUtil.createMarkdownComponent(message, true, CUSTOM_CSS);
        messageLabel.setMaxWidth(messageLabel.getMaxWidth() - 32);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            Object result = messageLabel.getEngine().executeScript(IS_WEBVIEW_SCROLLABLE_JS);
            if (Boolean.FALSE.equals(result)) {
                messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
            }
        });
        messageLabel.getStyleClass().addAll("message-bubble", "received");
        loadingBox.getChildren().addAll(loadingIndicator, messageLabel);

        contentBox.getChildren().addAll(userLabel, loadingBox);
        messageBox.getChildren().addAll(contentBox, new Region());
        HBox.setHgrow(messageBox.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);

        return messageBox;
    }

    private HBox createContextActions(ChatMessage message) {
        HBox contextActions = new HBox(8);
        contextActions.setPadding(new Insets(4));
        contextActions.setAlignment(Pos.CENTER_RIGHT);

        Button deleteMsg = new Button();
        deleteMsg.getStyleClass().add("icon-button");
        SvgImageView deleteIcon = new SvgImageView();
        deleteIcon.setFitWidth(16);
        deleteIcon.setFitHeight(16);
        deleteIcon.setPath("/org/rawedit/unitseditor/assets/icons/delete.svg");
        deleteMsg.setGraphic(deleteIcon);
        deleteMsg.setOnAction(event -> {
            int index = currentChat.messages.indexOf(message);
            if (index >= 0) {
                // Remove the send message
                currentChat.messages.remove(index);
                messagesContainer.getChildren().remove(index);
                // Remove the answer if existing
                if (index < currentChat.messages.size()) {
                    currentChat.messages.remove(index);
                    messagesContainer.getChildren().remove(index);
                }
            }
        });

        Button copyMsg = new Button();
        copyMsg.getStyleClass().add("icon-button");
        SvgImageView copyIcon = new SvgImageView();
        copyIcon.setFitWidth(16);
        copyIcon.setFitHeight(16);
        copyIcon.setPath("/org/rawedit/unitseditor/assets/icons/content_copy.svg");
        copyMsg.setGraphic(copyIcon);
        copyMsg.setOnAction(event -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            ClipboardContent content = new ClipboardContent();
            content.putString(message.message);
            clipboard.setContent(content);
            NotificationManager.getInstance().show(
                    new Notification(
                            bundle.getString("copilot.notification.message_copied.title"),
                            bundle.getString("copilot.notification.message_copied.content")
                    )
            );
        });

        contextActions.getChildren().addAll(copyMsg, deleteMsg);

        return contextActions;
    }

    /**
     * Scrolls the message container to the bottom to display the latest messages. Uses
     * {@link Platform#runLater(Runnable)} to ensure the scroll happens after layout.
     */
    private void scrollToBottom() {
        Platform.runLater(() -> messagesScrollPane.setVvalue(1.0));
    }

    private void setMessageIn(HBox messageBox, String msg, boolean sent) {
        if (messageBox == null) {
            log.warning("Intermediate message box is null, cannot set message.");
            return;
        }
        VBox content = (VBox) messageBox.getChildren().get(sent ? 1 : 0);
        WebView messageLabel = (WebView) content.getChildren().get(1);
        messageLabel.getEngine().loadContent(FXUtil.renderHtmlFromMarkdown(msg, true, CUSTOM_CSS));
        scrollToBottom();
    }

    // ---------------
    // FXML Actions --
    // ---------------

    /**
     * FXML event handler invoked when the user clicks the "Create New Chat" button. Triggers the
     * {@code onCreateNewChat} callback if set.
     */
    @FXML
    private void createNewChat() {
        Chat newChat = Chat.createNewChat("New Chat");
        chatStorage.addChat(newChat);
        chatStorage.save();
        showChatView(newChat);

        if (onCreateNewChat.get() != null) {
            onCreateNewChat.get().accept(null);
        }
    }

    /**
     * FXML event handler invoked when the user sends a message. Retrieves the message text from the input area, trims
     * whitespace, triggers the {@code onSendMessage} callback, and clears the input field. Messages containing only
     * whitespace are not sent.
     */
    @FXML
    private void sendMessage() {
        if (sendButton.getGraphic().getId() != null
                && sendButton.getGraphic().getId().equalsIgnoreCase("stop")) {
            agent.stop();
            enableSendButton(true);
            if (indeterminate) messagesContainer.getChildren().removeLast(); // Remove loading indicator
            messagesContainer.getChildren().removeLast(); // Remove intermediate message
            addReceivedMessage("Copilot", "Message was interrupted", "");
        } else {
            String message = messageInputArea.getText().trim();
            if (message.isEmpty()) return;
            intermediateMessageBox = null;
            intermediateMessage = "";
            clearMessageInput();
            // Add Message to storage
            ChatMessage cm = new ChatMessage();
            cm.role = ChatMessage.Role.USER;
            cm.message = message;
            currentChat.messages.add(cm);
            chatStorage.save();
            // Add Sent message
            addSentMessage(cm, "");
            // Add Loading message
            addReceivedLoadingMessage(
                    "Copilot",
                    bundle.getString("copilot.model_loading").formatted(model.getName())
            );

            agent.run(message, new CopilotAgentCallback());

            if (onSendMessage.get() != null) {
                onSendMessage.get().accept(message);
                messageInputArea.clear();
            }
            enableSendButton(false);
        }
    }

    /**
     * FXML event handler invoked when the user clicks the "Attach File" button. Triggers the {@code onAttachFile}
     * callback if set.
     */
    @FXML
    private void attachFile() {
        // TODO: Handle File Attachment

        if (onAttachFile.get() != null) {
            onAttachFile.get().accept(null);
        }
    }

    // ------------------
    // Getter & Setter --
    // ------------------

    /**
     * Gets the current chat name.
     *
     * @return the chat name string
     */
    public String getChatName() {
        return chatName.get();
    }

    /**
     * Sets the chat name and updates the UI label.
     *
     * @param name the new chat name
     */
    public void setChatName(String name) {
        this.chatName.set(name);
    }

    /**
     * Gets the observable property for the chat name. Can be bound to other properties for reactive updates.
     *
     * @return the chatName ObjectProperty
     */
    public ObjectProperty<String> chatNameProperty() {
        return chatName;
    }

    /**
     * Gets the current callback handler for showing chat history.
     *
     * @return the onShowChatHistory consumer, or null if not set
     */
    public Consumer<Void> getOnShowChatHistory() {
        return onShowChatHistory.get();
    }

    /**
     * Sets the callback handler for showing chat history.
     *
     * @param handler the consumer to invoke when showing history, or null to clear
     */
    public void setOnShowChatHistory(Consumer<Void> handler) {
        this.onShowChatHistory.set(handler);
    }

    /**
     * Gets the current callback handler for creating new chats.
     *
     * @return the onCreateNewChat consumer, or null if not set
     */
    public Consumer<Void> getOnCreateNewChat() {
        return onCreateNewChat.get();
    }

    /**
     * Sets the callback handler for creating new chats.
     *
     * @param handler the consumer to invoke when creating a new chat, or null to clear
     */
    public void setOnCreateNewChat(Consumer<Void> handler) {
        this.onCreateNewChat.set(handler);
    }

    /**
     * Gets the current callback handler for sending messages.
     *
     * @return the onSendMessage consumer, or null if not set
     */
    public Consumer<String> getOnSendMessage() {
        return onSendMessage.get();
    }

    /**
     * Sets the callback handler for sending messages.
     *
     * @param handler the consumer to invoke when a message is sent (receives message text), or null to clear
     */
    public void setOnSendMessage(Consumer<String> handler) {
        this.onSendMessage.set(handler);
    }

    /**
     * Gets the current callback handler for file attachment.
     *
     * @return the onAttachFile consumer, or null if not set
     */
    public Consumer<Void> getOnAttachFile() {
        return onAttachFile.get();
    }

    /**
     * Sets the callback handler for file attachment.
     *
     * @param handler the consumer to invoke when attaching a file, or null to clear
     */
    public void setOnAttachFile(Consumer<Void> handler) {
        this.onAttachFile.set(handler);
    }

    /**
     * Gets the current text in the message input area.
     *
     * @return the message input text
     */
    public String getMessageInput() {
        return messageInputArea.getText();
    }

    /**
     * Clears the message input area.
     */
    public void clearMessageInput() {
        messageInputArea.clear();
    }

    /**
     * Gets the current text in the chat search field.
     *
     * @return the search query text
     */
    public String getChatSearchInput() {
        return chatSearchField.getText();
    }

    /**
     * Sets the text in the chat search field.
     *
     * @param query the search query text
     */
    public void setChatSearchInput(String query) {
        chatSearchField.setText(query);
    }

    /**
     * Gets the chat search TextField component for direct access. Allows external listeners to be attached to the
     * search field.
     *
     * @return the chatSearchField TextField
     */
    public TextField getChatSearchField() {
        return chatSearchField;
    }

    public void setOnCollapseClicked(Runnable handler) {
        onCollapseClicked = handler;
    }

    private void enableSendButton(boolean enable) {
        if (enable) {
            SvgImageView svgImageView = new SvgImageView();
            svgImageView.setFitHeight(24);
            svgImageView.setFitWidth(24);
            svgImageView.setPath("/org/rawedit/unitseditor/assets/icons/send.svg");
            svgImageView.setId("send");
            sendButton.setGraphic(svgImageView);
        } else {
            SvgImageView svgImageView = new SvgImageView();
            svgImageView.setFitHeight(24);
            svgImageView.setFitWidth(24);
            svgImageView.setPath("/org/rawedit/unitseditor/assets/icons/stop.svg");
            svgImageView.setId("stop");
            SvgImageView clip = new SvgImageView();
            clip.setFitHeight(24);
            clip.setFitWidth(24);
            clip.setPath("/org/rawedit/unitseditor/assets/icons/stop.svg");
            svgImageView.setClip(clip);
            svgImageView.setEffect(new Blend(
                    BlendMode.MULTIPLY,
                    new ColorAdjust(),
                    new ColorInput(
                            0, 0,
                            svgImageView.getFitWidth(), svgImageView.getFitHeight(),
                            Color.RED
                    )
            ));
            sendButton.setGraphic(svgImageView);
        }
    }

    // ──────────────────────────
    // Internal Agent Callback ──
    // ──────────────────────────

    public class CopilotAgentCallback implements AgentCallback {

        private String lastToolCall;
        private String toolCalls;

        @Override
        public void onStart() {
            // Handle start of streaming
            if (intermediateMessage == null || intermediateMessage.isEmpty()) {
                Platform.runLater(() -> {
                    messagesContainer.getChildren().removeLast();
                    addReceivedLoadingMessage(
                            "Copilot",
                            bundle.getString("copilot.model_thinking").formatted(model.getName())
                    );
                });
            }
            indeterminate = false;
            intermediateMessage = "...";
            toolCalls = "";
        }

        @Override
        public void onToken(String token) {
            if (token == null || token.isEmpty()) return;
            if (intermediateMessage.equalsIgnoreCase("...")) {
                intermediateMessage = "";
                // Remove the loading message box
                Platform.runLater(() -> {
                    messagesContainer.getChildren().removeLast();
                    intermediateMessageBox = createReceivedMessageBox("Copilot", intermediateMessage, "");
                    messagesContainer.getChildren().add(intermediateMessageBox);
                    addReceivedLoadingMessage("", "Answer in progress...");
                    indeterminate = true;
                });
            }
            intermediateMessage += token;
            Platform.runLater(() -> setMessageIn(intermediateMessageBox, intermediateMessage, false));
        }

        @Override
        public void onToolCall(ToolCall call) {
            String statusMsg = agent.getToolStatusMessage(call.toolName);
            if (intermediateMessage.equalsIgnoreCase("...")) {
                Platform.runLater(() -> {
                    messagesContainer.getChildren().removeLast();
                    intermediateMessageBox = createReceivedMessageBox("Copilot", intermediateMessage, "");
                    messagesContainer.getChildren().add(intermediateMessageBox);
                    addReceivedLoadingMessage("", "Answer in progress...");
                    indeterminate = true;
                });
                intermediateMessage = "## Tool Calls\n";
                toolCalls = "## Tool Calls\n";
            }
            lastToolCall = "- %s \n".formatted(statusMsg);
            intermediateMessage += lastToolCall;
            toolCalls += lastToolCall;
            Platform.runLater(() -> setMessageIn(intermediateMessageBox, intermediateMessage, false));
        }

        @Override
        public void onToolResult(ToolCall call, String result) {
            log.debug("Tool '%s' result: %s".formatted(call.toolName, result));
            boolean error = result.toLowerCase().startsWith("error");
            String successString = "✅";
            String errorString = "❌";
            int l = lastToolCall.length();
            // NOTE: The empty line at the end is required for Markdown to render correctly, do not trim or remove it.
            String toolResult = """
                    <details>
                      <summary>%s %s</summary>
                      <pre><code>%s</code></pre>
                      <hr>
                      <pre><code>%s</code></pre>
                    </details>
                    
                    """
                    .formatted(
                            error ? errorString : successString,
                            lastToolCall.substring(2, l - 1)
                                    .replaceFirst("\\*\\*", "<b>")
                                    .replaceFirst("\\*\\*", "</b>"),
                            FXUtil.convertMarkdownToHTML(call.params.toString(4)),
                            FXUtil.convertMarkdownToHTML(result)
                    );
            intermediateMessage = intermediateMessage.substring(0, intermediateMessage.length() - l) + toolResult;
            toolCalls = toolCalls.substring(0, toolCalls.length() - l) + toolResult;
            if (intermediateMessageBox != null) {
                Platform.runLater(() -> setMessageIn(intermediateMessageBox, intermediateMessage, false));
            }
        }

        @Override
        public void onConfirmationRequired(ToolCall call, ConfirmationCallback confirm) {
            String description = buildConfirmationDescription(call);
            Platform.runLater(() -> {
                messagesContainer.getChildren().removeLast();
                addConfirmationMessage(description, confirm);
            });
        }

        @Override
        public void onComplete(String finalResponse) {
            Platform.runLater(() -> {
                if (indeterminate) messagesContainer.getChildren().removeLast(); // Remove loading indicator
                if (intermediateMessageBox != null) {
                    setMessageIn(intermediateMessageBox, toolCalls + finalResponse, false);
                } else {
                    messagesContainer.getChildren().removeLast(); // Remove intermediate message
                    addReceivedMessage("Copilot", toolCalls + finalResponse, "");
                }
                intermediateMessage = "";
                intermediateMessageBox = null;
                enableSendButton(true);
            });
            ChatMessage message = new ChatMessage();
            message.role = ChatMessage.Role.ASSISTANT;
            message.message = toolCalls + finalResponse;
            currentChat.messages.add(message);
            chatStorage.save();
        }

        @Override
        public void onError(Exception e) {
            log.error(e);
            Platform.runLater(() -> {
                if (indeterminate) messagesContainer.getChildren().removeLast(); // Remove loading indicator
                messagesContainer.getChildren().removeLast(); // Remove intermediate indicator
                addReceivedMessage("Copilot", "❌ " + e.getMessage(), "");
                intermediateMessage = "";
                intermediateMessageBox = null;
                enableSendButton(true);
            });
        }
    }

    private String buildConfirmationDescription(ToolCall call) {
        return "**Copilot** wants to execute: `%s`\n\nParameters:\n```json\n%s\n```\n\n✅ Approve or ❌ Reject?"
                .formatted(call.toolName, call.params.toString(2));
    }

    private void addConfirmationMessage(String description, AgentCallback.ConfirmationCallback confirm) {
        HBox msgBox = createReceivedMessageBox("Copilot", description, "");
        Button approveBtn = new Button("✅ Approve");
        Button rejectBtn = new Button("❌ Reject");
        approveBtn.setOnAction(e -> {
            disableButtons(approveBtn, rejectBtn);
            confirm.approve();
        });
        rejectBtn.setOnAction(e -> {
            disableButtons(approveBtn, rejectBtn);
            confirm.reject();
        });
        VBox content = (VBox) msgBox.getChildren().getFirst();
        HBox actions = new HBox(8, approveBtn, rejectBtn);
        content.getChildren().add(actions);
        messagesContainer.getChildren().add(msgBox);
        scrollToBottom();
    }

    private void disableButtons(Button... buttons) {
        Platform.runLater(() -> {
            for (Button b : buttons) b.setDisable(true);
        });
    }
}
