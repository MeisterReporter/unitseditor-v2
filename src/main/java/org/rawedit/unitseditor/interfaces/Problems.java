package org.rawedit.unitseditor.interfaces;

import org.rawedit.unitseditor.error.problems.DisplayableProblem;

import java.util.ArrayList;

public interface Problems {

    ArrayList<DisplayableProblem> getProblems();

    void addProblem(DisplayableProblem problem);
}
