package org.rawedit.unitseditor.error.problems;

import org.rawedit.unitseditor.unit.Unit;

public class HardpointNotFoundProblem extends DisplayableProblem {

    public HardpointNotFoundProblem(Unit unit, String hardpointName) {
        super();
        setType(Type.WARNING);
        setMessage("Hardpoint '%s' not found for unit '%s'".formatted(hardpointName, unit.getName()));
    }
}
