package org.rawedit.javafx.window;

import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.rawedit.logging.Logger;

import java.util.Queue;
import java.util.ResourceBundle;

/**
 * Base class for a window, it must be the parent of every JavaFX controller/window, except the launching application.
 *
 * @author Meister Reporter
 * @version 1.3
 */
public class BaseWindow {

    protected Scene scene;
    protected Stage stage;
    protected ResourceBundle bundle;

    private EventHandler<WindowEvent> onCloseEvent;

    /**
     * This method will be called by the {@link WindowBuilder} to insert vital arguments.
     *
     * @param args The {@link Queue} of arguments.
     */
    public void putArguments(Queue<Object> args) {
        scene = (Scene) args.poll();
        stage = (Stage) args.poll();
        bundle = (ResourceBundle) args.poll();
        this.stage.setOnHiding(event -> {
            if (onCloseEvent != null) {
                onCloseEvent.handle(event);
            }
        });
    }

    /**
     * This method gets called after the window was successfully opened. It can be used to bind specific events to the
     * components.
     */
    public void windowOpened() {
        // Functionality should be added by the children
    }

    /**
     * Hide the window. It called the {@link EventHandler} responsible for closing an window. The window can later be
     * reopened.
     */
    public void hideWindow() {
        Platform.runLater(() -> {
            if (stage != null) {
                stage.hide();
            } else if (scene != null && scene.getWindow() != null) {
                scene.getWindow().hide();
            }
        });
    }

    /**
     * Run code on the JavaFX Application Thread after a delay.
     *
     * @param r     The code which should be run ({@see Runnable})
     * @param delay The delay in milliseconds after which the code will be run.
     */
    protected void runOnUIThread(final Runnable r, long delay) {
        new Thread(() -> {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Logger.getNeutralInstance().error(e);
                return;
            }
            Platform.runLater(r);
        }).start();
    }

    /**
     * Run code on the JavaFX Application Thread.
     *
     * @param r The code which should be run ({@see Runnable})
     */
    protected void runOnUIThread(final Runnable r) {
        Platform.runLater(r);
    }

    ////////////
    // Setter //
    ////////////

    /**
     * Set the {@link EventHandler} which should be called when the window gets closed.
     *
     * @param onCloseEvent The {@link EventHandler} to call.
     */
    public void setOnCloseEvent(EventHandler<WindowEvent> onCloseEvent) {
        this.onCloseEvent = onCloseEvent;
    }
}
