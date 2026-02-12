package org.rawedit.unitseditor.global.projectilelinks;

public class ProjectileLink {

    public String tagToReplace = "Tooltip_Text";
    public String projectileName = "";
    public String replacementName = "";

    public ProjectileLink() {

    }

    public ProjectileLink(String tagToReplace, String projectileName, String replacementName) {
        this.tagToReplace = tagToReplace;
        this.projectileName = projectileName;
        this.replacementName = replacementName;
    }

}
