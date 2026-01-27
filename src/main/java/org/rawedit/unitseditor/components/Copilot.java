package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import org.jetbrains.annotations.NotNull;
import org.rawedit.ai.chat.Chat;
import org.rawedit.ai.chat.ChatMessage;
import org.rawedit.ai.chat.ChatStorage;
import org.rawedit.ai.llm.LanguageModel;
import org.rawedit.ai.llm.LanguageModelFactory;
import org.rawedit.ai.llm.StreamCallback;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.FXUtil;

import java.io.IOException;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * A comprehensive chat/copilot UI component that provides a complete messaging interface
 * for displaying chat history, messages, and file attachments.
 *
 * <p>This component extends {@link BorderPane} and is designed to integrate seamlessly
 * with JavaFX applications. It supports both a chat view for active conversations and
 * a history view for browsing previous chat sessions.</p>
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
 *
 * @author Units Editor Team
 * @version 2.0
 * @see StackPane
 * @see ObjectProperty
 */
public class Copilot extends StackPane {

    private static final Logger log = Logger.getClientInstance();

    private static final String CUSTOM_CSS = "/org/rawedit/unitseditor/assets/css/message.css";

    /**
     * Observable property for the current chat name. This property is displayed
     * in the chat name label and can be bound to model properties.
     */
    private final ObjectProperty<String> chatName = new SimpleObjectProperty<>(this, "chatName", "Chat");

    /**
     * Callback handler invoked when the user requests to view chat history.
     * The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onShowChatHistory = new SimpleObjectProperty<>(this,
            "onShowChatHistory");

    /**
     * Callback handler invoked when the user creates a new chat conversation.
     * The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onCreateNewChat = new SimpleObjectProperty<>(this,
            "onCreateNewChat");

    /**
     * Callback handler invoked when the user sends a message.
     * The consumer receives the message text as parameter.
     */
    private final ObjectProperty<Consumer<String>> onSendMessage = new SimpleObjectProperty<>(this,
            "onSendMessage");

    /**
     * Callback handler invoked when the user attempts to attach a file.
     * The consumer receives null as parameter.
     */
    private final ObjectProperty<Consumer<Void>> onAttachFile = new SimpleObjectProperty<>(this,
            "onAttachFile");

    @FXML
    private Label chatNameLabel;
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

    private final SettingsManager settingsManager = SettingsManager.getInstance();
    private final ChatStorage chatStorage;

    private Chat currentChat;
    private LanguageModel model;

    private String intermediateMessage = "";
    private HBox intermediateMessageBox;

    /**
     * Constructs a new Copilot component. Loads the FXML layout and initializes
     * all UI components and event handlers.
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
     * Loads the Copilot FXML layout file and applies it to this BorderPane.
     * The FXML is loaded with language-specific resource bundles.
     *
     * @throws RuntimeException if the FXML file cannot be found or loaded
     */
    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/copilot.fxml")
        );
        loader.setResources(ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader()));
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
     * Initializes all UI components after FXML loading. Sets up property bindings,
     * text wrapping, and auto-scroll behavior for the message view.
     */
    private void initialize() {
        chatName.addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                chatNameLabel.setText(newVal);
            }
        });
        chatNameLabel.setText(chatName.get());

        messageInputArea.setWrapText(true);
    }

    /**
     * Updates the large language model instance based on current settings.
     */
    public void updateLargeLanguageModel() {
        model = LanguageModelFactory.of(settingsManager.getGlobal(), new CopilotStreamingCallback());
    }

    // ---------------
    // Chat History --
    // ---------------

    /**
     * Switches the UI to display the chat history view and triggers the
     * {@code onShowChatHistory} callback if set.
     *
     * <p>This method hides the active chat view and makes the history view visible.</p>
     */
    public void showChatHistory() {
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
            this.addChatHistoryItem(chat);
        }

        chatNameLabel.setText("History");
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
                    addSentMessage(message.message, "");
                } else {
                    addReceivedMessage("Copilot", message.message, "");
                }
            }

            setChatName(chat.name);
            currentChat = chat;
            model.setChat(chat);
        }
    }

    /**
     * Adds a new chat history item to the history container.
     *
     * @param chat the Chat object representing the chat session to add
     */
    public void addChatHistoryItem(Chat chat) {
        VBox chatItem = createChatHistoryItem(chat.name, chat.messages.isEmpty() ? "..." : chat.messages.getLast().message);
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
     * @return a styled VBox component representing the chat history item
     */
    private VBox createChatHistoryItem(@NotNull String chatName, @NotNull String lastMessage) {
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
        headerBox.getChildren().add(nameLabel);

        String msg = lastMessage.length() > 50 ? lastMessage.substring(0, 50) + "..." : lastMessage;
        Label messageLabel = new Label(msg);
        messageLabel.setStyle("-fx-text-fill: -color-text-muted;");
        messageLabel.setWrapText(true);

        chatItem.getChildren().addAll(headerBox, messageLabel);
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
    public void addSentMessage(@NotNull String message, @NotNull String timestamp) {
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
    public void addMessageWithAttachment(@NotNull String userName, @NotNull String message,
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

        WebView messageLabel = FXUtil.createMarkdownComponent(message, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
        });
        messageLabel.getStyleClass().addAll("message-bubble", "received");

        Label timeLabel = new Label(timestamp);
        timeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");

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
     * @return a styled HBox component representing the sent message
     */
    private HBox createSentMessageBox(@NotNull String message, @NotNull String timestamp) {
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

        WebView messageLabel = FXUtil.createMarkdownComponent(message, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
        });
        messageLabel.getStyleClass().addAll("message-bubble", "sent");

        Label timeLabel = new Label(timestamp);
        timeLabel.setStyle("-fx-text-fill: -color-text-muted; -fx-font-size: 11;");

        contentBox.getChildren().addAll(userLabel, messageLabel, timeLabel);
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
     * @return a styled HBox component representing the message with attachment
     */
    private HBox createMessageWithAttachmentBox(@NotNull String userName, @NotNull String message,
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

        WebView messageLabel = FXUtil.createMarkdownComponent(message, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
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
        WebView messageLabel = FXUtil.createMarkdownComponent(message, CUSTOM_CSS);
        messageLabel.setOnScroll(evt -> {
            evt.consume();
            messageLabel.getParent().fireEvent(evt.copyFor(messageLabel.getParent(), messageLabel.getParent()));
        });
        messageLabel.getStyleClass().addAll("message-bubble", "received");
        loadingBox.getChildren().addAll(loadingIndicator, messageLabel);

        contentBox.getChildren().addAll(userLabel, loadingBox);
        messageBox.getChildren().addAll(contentBox, new Region());
        HBox.setHgrow(messageBox.getChildren().get(1), javafx.scene.layout.Priority.ALWAYS);

        return messageBox;
    }

    /**
     * Scrolls the message container to the bottom to display the latest messages.
     * Uses {@link Platform#runLater(Runnable)} to ensure the scroll happens after layout.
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
        messageLabel.getEngine().loadContent(FXUtil.renderHtmlFromMarkdown(msg, CUSTOM_CSS));
    }

    // ---------------
    // FXML Actions --
    // ---------------

    /**
     * FXML event handler invoked when the user clicks the "Create New Chat" button.
     * Triggers the {@code onCreateNewChat} callback if set.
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
     * FXML event handler invoked when the user sends a message.
     * Retrieves the message text from the input area, trims whitespace,
     * triggers the {@code onSendMessage} callback, and clears the input field.
     * Messages containing only whitespace are not sent.
     */
    @FXML
    private void sendMessage() {
        String message = messageInputArea.getText().trim();
        if (message.isEmpty()) return;
        intermediateMessageBox = null;
        intermediateMessage = "";
        clearMessageInput();
        // Add Sent message
        addSentMessage(message, "");
        // Add Loading message
        addReceivedLoadingMessage("Copilot", "**%s** is loading...".formatted(model.getName()));

        new Thread(() -> {
            try {
                String result = model.query(message);
                String extracted = model.getTextFromResponse(result);
                // Add the final message to the chat view
                Platform.runLater(() -> setMessageIn(intermediateMessageBox, extracted, false));
                chatStorage.save();
                log.debug("Copilot Result: " + result);
            } catch (IOException e) {
                messageInputArea.setText(message);
                log.error(e);
            }
            // Intermediate message state gets reset by StreamCallback onComplete or onError
        }).start();

        if (!message.isEmpty() && onSendMessage.get() != null) {
            onSendMessage.get().accept(message);
            messageInputArea.clear();
        }
    }

    /**
     * FXML event handler invoked when the user clicks the "Attach File" button.
     * Triggers the {@code onAttachFile} callback if set.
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
     * Gets the observable property for the chat name.
     * Can be bound to other properties for reactive updates.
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
     * Gets the chat search TextField component for direct access.
     * Allows external listeners to be attached to the search field.
     *
     * @return the chatSearchField TextField
     */
    public TextField getChatSearchField() {
        return chatSearchField;
    }

    // ==============================
    // Internal Streaming Callback ==
    // ==============================

    public class CopilotStreamingCallback implements StreamCallback {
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
                });
            }
            intermediateMessage += token;
            Platform.runLater(() -> setMessageIn(intermediateMessageBox, intermediateMessage, false));
        }

        @Override
        public void onStart() {
            // Handle start of streaming
            if (intermediateMessage == null || intermediateMessage.isEmpty()) {
                Platform.runLater(() -> {
                    messagesContainer.getChildren().removeLast();
                    addReceivedLoadingMessage("Copilot", "**%s** is thinking...".formatted(model.getName()));
                });
            }
            intermediateMessage = "...";
        }

        @Override
        public void onComplete(String fullResponse) {
            // Handle completion of streaming
            if (intermediateMessageBox != null) {
                intermediateMessage = fullResponse;
                Platform.runLater(() -> {
                    setMessageIn(intermediateMessageBox, intermediateMessage, false);
                    intermediateMessage = "";
                    intermediateMessageBox = null;
                });
            }
        }

        @Override
        public void onError(Exception e) {
            // TODO: Handle error during streaming
            log.error(e);
            if (intermediateMessage.equalsIgnoreCase("...")) {
                // No content has come in and there was an error
                intermediateMessage = "";
                intermediateMessageBox = null;
                // Remove the loading message box
                Platform.runLater(() -> {
                    messagesContainer.getChildren().removeLast();
                    addReceivedMessage("Copilot", e.getMessage(), "");
                });
            } else {
                // Content did come in, but there was an error
                Platform.runLater(() -> {
                    setMessageIn(intermediateMessageBox, e.getMessage(), false);
                    intermediateMessage = "";
                    intermediateMessageBox = null;
                });
            }
        }
    }
}
