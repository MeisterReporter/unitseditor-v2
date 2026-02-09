package org.rawedit.unitseditor.components.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.MultipleSelectionModel;

public class NoSelectionModel<T> extends MultipleSelectionModel<T> {
    
    @Override
    public ObservableList<Integer> getSelectedIndices() {
        return FXCollections.emptyObservableList();
    }

    @Override
    public ObservableList<T> getSelectedItems() {
        return FXCollections.emptyObservableList();
    }

    @Override
    public void selectIndices(int index, int... indices) {
        // No-op
    }

    @Override
    public void selectAll() {
        // No-op
    }

    @Override
    public void selectFirst() {
        // No-op
    }

    @Override
    public void selectLast() {
        // No-op
    }

    @Override
    public void clearAndSelect(int index) {
        // No-op
    }

    @Override
    public void select(int index) {
        // No-op
    }

    @Override
    public void select(T obj) {
        // No-op
    }

    @Override
    public void clearSelection(int index) {
        // No-op
    }

    @Override
    public void clearSelection() {
        // No-op
    }

    @Override
    public boolean isSelected(int index) {
        return false;
    }

    @Override
    public boolean isEmpty() {
        return true;
    }

    @Override
    public void selectPrevious() {
        // No-op
    }

    @Override
    public void selectNext() {
        // No-op
    }
}