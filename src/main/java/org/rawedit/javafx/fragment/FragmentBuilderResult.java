package org.rawedit.javafx.fragment;

import javafx.scene.Parent;

/**
 * This class holds the result of the {@link FragmentBuilder#create()} method.
 *
 * @param fragment   The created fragment
 * @param controller The controller of the fragment
 */
public record FragmentBuilderResult(Parent fragment, Object controller) {

}
