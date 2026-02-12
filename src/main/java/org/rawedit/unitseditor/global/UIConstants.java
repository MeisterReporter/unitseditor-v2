package org.rawedit.unitseditor.global;

import javax.swing.BorderFactory;
import javax.swing.JComponent;

@Deprecated
public class UIConstants {

    public static final String[] darkThemes = {
            "FlatLaf Dark",
            "FlatLaf Darcula"
    };

    public static final int PADDING_FRIGGIN_HUGE = 32;
    public static final int PADDING_HUGE = 16;
    public static final int PADDING_LARGE = 8;
    public static final int PADDING_MIDDLE = 4;
    public static final int PADDING_SMALL = 2;

    public static void setMargin(JComponent view, int padding) {
        view.setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
    }

    public static void setMargin(JComponent view, int top, int left, int bottom, int right) {
        view.setBorder(BorderFactory.createEmptyBorder(top, left, bottom, right));
    }

}
