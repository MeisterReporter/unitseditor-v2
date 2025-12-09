package org.rawedit.javafx.fragment;

import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.layout.Pane;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;

import java.util.Queue;
import java.util.ResourceBundle;

/**
 * Base class for a fragment. A Fragment is a part of a window. It can be used to separate the logic of a window into
 * several smaller parts.
 *
 * @author Meister Reporter
 * @version 1.2
 */
public class BaseFragment {

    protected Parent parent;
    protected ResourceBundle bundle;
    private FragmentRemoveRequest removeRequest;

    /**
     * This method will be called by the {@link WindowBuilder} to insert vital arguments.
     *
     * @param args The {@link Queue} of arguments.
     */
    public void putArguments(Queue<Object> args) {
        parent = (Parent) args.poll();
        bundle = (ResourceBundle) args.poll();
    }

    /**
     * Called when the fragment is added to its parent. Must be called manually.
     */
    public void addedToParent() {

    }

    public void requestRemoval() {
        if (removeRequest != null) {
            removeRequest.requestFragmentRemoval(this);
        }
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
    // Getter //
    ////////////

    public Parent getRoot() {
        return parent;
    }

    ////////////
    // Setter //
    ////////////

    public void setRemoveRequest(FragmentRemoveRequest removeRequest) {
        this.removeRequest = removeRequest;
    }

    ///////////////////////////
    // Static helper methods //
    ///////////////////////////

    public static <P extends Pane> void addToContainer(P root, BaseFragment fragment) {
        addToContainer(root, fragment, null);
    }

    public static <P extends Pane> void addToContainer(P root, BaseFragment fragment, AddedFragmentFillBehavior<P> fillBehavior) {
        root.getChildren().add(fragment.parent);
        fragment.addedToParent();
        if (fillBehavior != null) {
            fillBehavior.fill(root, fragment);
        }
    }
}
