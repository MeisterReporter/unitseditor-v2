package org.rawedit.javafx.fragment;

import javafx.scene.layout.Pane;

/**
 * A behavior that is called when a fragment is added to a root.
 *
 * @param <P> The type of the root
 *
 * @author Meister Reporter
 * @version 1.0
 */
public interface AddedFragmentFillBehavior<P extends Pane> {

    /**
     * You can define a custom fill behavior for the added fragment.
     *
     * @param root     The root where the fragment was added to
     * @param fragment The fragment itself
     */
    void fill(P root, BaseFragment fragment);
}
