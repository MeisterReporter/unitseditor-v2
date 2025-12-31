package org.rawedit.unitseditor.components;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;

/**
 * Example usage of ProgressNotificationCenter component.
 * This is a demonstration of how to use the component in your application.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public class ProgressNotificationCenterExample extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        primaryStage.setTitle("Progress Notification Center Example");

        VBox root = new VBox(10);
        root.setPadding(new Insets(20));

        // Create and add the ProgressNotificationCenter
        ProgressNotificationCenter notificationCenter = new ProgressNotificationCenter();
        root.getChildren().add(notificationCenter);

        // Create some example notifications
        ProgressNotificationManager manager = ProgressNotificationManager.getInstance();

        Thread thread1 = new Thread(() -> simulateTask(manager, "Datei Download", "Download lädt...", 0.5));
        Thread thread2 = new Thread(() -> simulateTask(manager, "Datei Verarbeitung", "Verarbeitet Datei 2/5", 0.2));

        thread1.setDaemon(true);
        thread2.setDaemon(true);
        thread1.start();
        thread2.start();

        Scene scene = new Scene(root, 800, 600);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    /**
     * Simulates a long-running task with progress updates.
     */
    private void simulateTask(ProgressNotificationManager manager, String title, String message, double progress) {
        ProgressNotification notification = manager.createNotification(title.toLowerCase().replace(" ", "_"), title);
        notification.setMessage(message);
        notification.setProgress(progress);

        // Simulate progress updates
        try {
            Thread.sleep(5000);
            notification.setCompleted(true);
            manager.removeNotification(notification.getId());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}

