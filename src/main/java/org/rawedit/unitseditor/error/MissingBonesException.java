package org.rawedit.unitseditor.error;

import org.rawedit.logging.Logger;

import java.util.ArrayList;

public class MissingBonesException extends Exception {

    private static final Logger log = Logger.getClientInstance();

    // List of missing bones
    private ArrayList<String> missingBones;
    // List of hardpoints related to the missing bones
    private ArrayList<String> relatingHardpoints;
    // List of additional errors
    private ArrayList<String> additionalErrors;

    // Name of the model
    private String modelName = "";

    /**
     * Default constructor for the MissingBonesException class. Initializes the ArrayLists for missing bones, relating
     * hardpoints, and additional errors.
     */
    public MissingBonesException() {
        missingBones = new ArrayList<>();
        relatingHardpoints = new ArrayList<>();
        additionalErrors = new ArrayList<>();
    }

    /**
     * Constructor for the MissingBonesException class. Sets the model name, missing bones, and relating hardpoints.
     *
     * @param modelName          The name of the model.
     * @param missingBones       The list of missing bones.
     * @param relatingHardpoints The list of hardpoints related to the missing bones.
     */
    public MissingBonesException(String modelName, ArrayList<String> missingBones,
                                 ArrayList<String> relatingHardpoints) {
        this.missingBones = missingBones;
        this.relatingHardpoints = relatingHardpoints;
        this.modelName = modelName;
    }

    /**
     * Returns the list of missing bones.
     *
     * @return The list of missing bones.
     */
    public ArrayList<String> getMissingBones() {
        return missingBones;
    }

    /**
     * Sets the list of missing bones.
     *
     * @param missingBones The list of missing bones.
     */
    public void setMissingBones(ArrayList<String> missingBones) {
        this.missingBones = missingBones;
    }

    /**
     * Returns the list of hardpoints related to the missing bones.
     *
     * @return The list of hardpoints related to the missing bones.
     */
    public ArrayList<String> getRelatingHardpoints() {
        return relatingHardpoints;
    }

    /**
     * Sets the list of hardpoints related to the missing bones.
     *
     * @param relatingHardpoints The list of hardpoints related to the missing bones.
     */
    public void setRelatingHardpoints(ArrayList<String> relatingHardpoints) {
        this.relatingHardpoints = relatingHardpoints;
    }

    /**
     * Returns the model name.
     *
     * @return The model name.
     */
    public String getModelName() {
        return modelName;
    }

    /**
     * Sets the model name.
     *
     * @param modelName The model name.
     */
    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    /**
     * Returns the list of additional errors.
     *
     * @return The list of additional errors.
     */
    public ArrayList<String> getAdditionalErrors() {
        return additionalErrors;
    }

    /**
     * Sets the list of additional errors.
     *
     * @param additionalErrors The list of additional errors.
     */
    public void setAdditionalErrors(ArrayList<String> additionalErrors) {
        this.additionalErrors = additionalErrors;
    }

    /**
     * Overrides the getMessage() method of the Exception class. Constructs and returns the error message based on the
     * missing bones, relating hardpoints, and additional errors.
     * <p>
     * IMPORTANT:
     * </br>
     * <b>missingBones</b> and <b>relatingHardpoints</b> should have the <b>same size</b>. If the sizes are different,
     * it indicates an
     * inconsistency in the data, and an error message will be generated.
     * </br>
     * If <b>missingBones</b> has elements, error handling with bones will be performed. Each missing bone and
     * <b>its corresponding relating hardpoint</b> will be checked. The additional error message for each case
     * will be appended to the overall error message.
     * </br>
     * If <b>additional errors</b> exist, they will be printed. These <b>additional errors</b> are <b>not necessarily
     * related</b> to missing bones or hardpoints.
     * </br>
     * </p>
     *
     * @return The error message as String.
     */
    @Override
    public String getMessage() {
        StringBuilder error = new StringBuilder();
        if ((missingBones.size() - relatingHardpoints.size()) != 0) {
            error = new StringBuilder("Missing Bones and Relating Hardpoints size are not equal");
            return error.toString();
        }
        if (modelName.isEmpty()) {
            error = new StringBuilder("No Model is selected, so no Bones are present");
            return error.toString();
        }

        if (!missingBones.isEmpty()) {
            log.message("Error Handling with Bones");

            // Error Handling with Bones
            for (int i = 0; i < missingBones.size(); i++) {
                String additionalError = additionalErrors.get(i);
                if (additionalError != null) {
                    if (missingBones.get(i) != null) {
                        error.append("Attachment Bone ").append(missingBones.get(i)).append(" from Hardpoint ")
                                .append(relatingHardpoints.get(i)).append(" is missing in Model ")
                                .append(this.modelName).append("\n").append(additionalError).append("\n");
                    } else if (relatingHardpoints.get(i) != null) {
                        error.append("The Hardpoint ").append(relatingHardpoints.get(i)).append(" has some problems: ")
                                .append(additionalError).append("\n");
                    } else {
                        error.append(additionalError).append("\n");
                    }
                } else if (missingBones.get(i) != null && relatingHardpoints.get(i) != null) {
                    error.append("Attachment Bone ").append(missingBones.get(i)).append(" from Hardpoint ")
                            .append(relatingHardpoints.get(i)).append(" is missing in Model ").append(this.modelName)
                            .append("\n");
                }
            }

            if (additionalErrors.size() > missingBones.size()) {
                log.message("Found unprinted Additional Errors");

                // Printing unprinted Additional Errors
                for (int i = missingBones.size(); i < additionalErrors.size(); i++) {
                    String additionalError = additionalErrors.get(i);
                    if (additionalError != null) {
                        error.append(additionalError).append("\n");
                    }
                }
            }
        } else {
            log.message("Printing only Additional Errors");

            // Printing only Additional Errors
            for (String additionalError : additionalErrors) {
                if (additionalError != null) {
                    error.append(additionalError).append("\n");
                }
            }
        }

        return error.toString();
    }
}
