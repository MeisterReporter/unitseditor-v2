package org.rawedit.unitseditor.error.problems;

public class MissingBonesProblem extends DisplayableProblem {

    public MissingBonesProblem(String cause, String boneName) {
        setType(Type.PROBLEM);
        setMessage("Bone %s is missing in model %s".formatted(boneName, cause));
    }
}
