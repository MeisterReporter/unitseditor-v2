package org.rawedit.unitseditor.error.problems;

public class WrongAlamoFormatProblem extends DisplayableProblem {

    public WrongAlamoFormatProblem(String modelName, String provided, String wanted) {
        setType(Type.PROBLEM);
        setMessage("Alamo File '%s' is actually a %s but required is a %s".formatted(modelName, provided, wanted));
    }
}
