package org.rawedit.unitseditor.global;

import java.text.SimpleDateFormat;
import java.util.Date;

public class TimeUtils {

    public static String dateToString(Date d) {
        if (d != null) {
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd_hh-mm-ss");
            return dateFormat.format(d);
        }

        return null;
    }

}
