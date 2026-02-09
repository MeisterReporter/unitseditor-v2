package org.rawedit.unitseditor.error.problems;

public class ProjectileNotFoundProblem extends DisplayableProblem {

    public ProjectileNotFoundProblem(String cause, String projectileName) {
        setType(Type.WARNING);
        setMessage("Could not find projectile with name '%s' for %s".formatted(projectileName, cause));
    }
}
