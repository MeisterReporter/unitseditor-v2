package org.rawedit.unitseditor.error.problems;

public class ModelDoesNotExistProblem extends DisplayableProblem {

    public ModelDoesNotExistProblem(String causingObject, String modelName) {
        setType(Type.PROBLEM);
        setMessage("Model %s does not exist, consider undefined behavior for '%s'".formatted(modelName, causingObject));
    }
}
