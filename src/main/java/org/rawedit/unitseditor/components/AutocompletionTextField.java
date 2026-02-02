package org.rawedit.unitseditor.components;
// Source - https://stackoverflow.com/a/40369435
// Posted by Ruslan  Gabbazov, modified by community. See post 'Timeline' for change history
// Retrieved 2026-01-30, License - CC BY-SA 3.0

import com.sun.javafx.scene.control.ContextMenuContent;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.util.FXUtil;

import java.util.LinkedList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

public class AutocompletionTextField extends TextField {
    //Local variables
    //entries to autocomplete
    private final SortedSet<String> entries;
    //popup GUI
    private final ContextMenu entriesPopup;

    private boolean skipUpdate = false;


    public AutocompletionTextField() {
        super();
        this.entries = new TreeSet<>();
        this.entriesPopup = new ContextMenu();

        setListener();
    }


    /**
     * "Suggestion" specific listeners
     */
    private void setListener() {
        //Add "suggestions" by changing text
        textProperty().addListener((observable, oldValue, newValue) -> {
            if (skipUpdate) {
                skipUpdate = false;
                return;
            }
            String enteredText = getText();
            //always hide suggestion if nothing has been entered
            if (enteredText == null || enteredText.isEmpty()) {
                entriesPopup.hide();
            } else {
                showPopup(enteredText);
            }
        });

        //Hide always by focus-in (optional) and out
        focusedProperty().addListener((observableValue, oldValue, newValue) -> {
            if (newValue) {
                showPopup(getText());
            } else {
                entriesPopup.hide();
            }
        });
    }

    private void showPopup(String text) {
        //filter all possible suggestions depends on "Text", case-insensitive
        List<String> filteredEntries = entries.stream()
                .filter(e -> e.toLowerCase().contains(text.toLowerCase()))
                .collect(Collectors.toList());
        //some suggestions are found
        if (!filteredEntries.isEmpty()) {
            //build popup - list of "CustomMenuItem"
            populatePopup(filteredEntries, text);
            if (!entriesPopup.isShowing()) { //optional
                entriesPopup.show(AutocompletionTextField.this, Side.BOTTOM, 0, 0); //position of popup
            }
            //no suggestions -> hide
        } else {
            entriesPopup.hide();
        }
    }


    /**
     * Populate the entry set with the given search results. Display is limited to 10 entries, for performance.
     *
     * @param searchResult The set of matching strings.
     */
    private void populatePopup(List<String> searchResult, String searchRequest) {
        //List of "suggestions"
        List<CustomMenuItem> menuItems = new LinkedList<>();
        //List size - 10 or founded suggestions count
        int maxEntries = 10;
        int count = Math.min(searchResult.size(), maxEntries);
        //Build list as set of labels
        for (int i = 0; i < count; i++) {
            final String result = searchResult.get(i);
            //label with graphic (text flow) to highlight founded subtext in suggestions
            VBox entry = new VBox();
            entry.getChildren().add(FXUtil.buildTextFlow(result, searchRequest));
            entry.setAlignment(Pos.CENTER_LEFT);
            entry.setStyle("-fx-cursor: hand");
            CustomMenuItem item = new CustomMenuItem(entry, true);
            menuItems.add(item);

            //if any suggestion is select set it into text and close popup
            item.setOnAction(actionEvent -> {
                setText(result);
                positionCaret(result.length());
                entriesPopup.hide();
            });
        }

        //"Refresh" context menu
        entriesPopup.getItems().clear();
        entriesPopup.getItems().addAll(menuItems);
    }


    /**
     * Get the existing set of autocomplete entries.
     *
     * @return The existing autocomplete entries.
     */
    public SortedSet<String> getEntries() {
        return entries;
    }

    public void setTextNoUpdate(String text) {
        this.skipUpdate = true;
        this.setText(text);
    }
}
