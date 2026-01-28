package org.rawedit.unitseditor.unit.indexing;

import org.rawedit.unitscreator.unit.Unit;

import java.io.File;

/**
 * TODO: This file may be obsolete
 */
public class UnitIndexData {

    private String name = "";
    private String fileName = "";

    private int indexInFile = Unit.EMPTY;
    private int fileIndex = Unit.EMPTY;

    private File file = null;

    public UnitIndexData(String unitName, String fileName, File file, int indexInFile, int fileIndex) {
        this.name = unitName;
        this.fileName = fileName;
        this.file = file;
        this.indexInFile = indexInFile;
        this.fileIndex = fileIndex;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public int getIndexInFile() {
        return indexInFile;
    }

    public int getFileIndex() {
        return fileIndex;
    }

    public File getFile() {
        return file;
    }
}
