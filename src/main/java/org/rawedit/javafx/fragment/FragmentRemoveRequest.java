package org.rawedit.javafx.fragment;

/**
 * Interface for fragments that want to request their removal from the parent.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public interface FragmentRemoveRequest {

    /**
     * Called when the fragment requests its removal. The removal of the fragment must be processed manually here.
     *
     * @param fragment A reference to the fragment itself.
     */
    void requestFragmentRemoval(BaseFragment fragment);
}
