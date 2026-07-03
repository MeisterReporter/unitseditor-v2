package org.rawedit.unitseditor.components.terminal;

import com.techsenger.jeditermfx.core.TerminalColor;
import com.techsenger.jeditermfx.core.TextStyle;
import com.techsenger.jeditermfx.ui.settings.DefaultSettingsProvider;
import javafx.scene.text.Font;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.util.Arrays;
import java.util.List;

/**
 * Adapts the JediTermFX default look to the Islands Dark theme colors used everywhere else in the app, and to the
 * user-configurable terminal font (see Program Settings > Tools).
 */
public class IslandsTerminalSettingsProvider extends DefaultSettingsProvider {

    private static final List<String> FONT_FALLBACK = Arrays.asList("Fira Code", "JetBrains Mono", "Consolas",
            "Courier New");
    private static final double DEFAULT_FONT_SIZE = 13;

    private static final TerminalColor BACKGROUND = TerminalColor.rgb(0x1E, 0x1F, 0x22); // -color-base-dark
    private static final TerminalColor FOREGROUND = TerminalColor.rgb(0xBC, 0xBE, 0xC4); // -color-text-primary

    /**
     * Resolves the configured terminal font family, falling back to the first installed font from
     * {@link #FONT_FALLBACK} if none is configured (or the configured one isn't installed).
     */
    public static String resolveFontFamily() {
        String configured = SettingsManager.getInstance().getGlobal().getString(ProgramSettings.KEY_TERMINAL_FONT_FAMILY);
        List<String> installed = Font.getFamilies();
        if (configured != null && !configured.isBlank() && installed.contains(configured)) {
            return configured;
        }
        return FONT_FALLBACK.stream().filter(installed::contains).findFirst().orElse("Monospaced");
    }

    /**
     * Resolves the configured terminal font size, falling back to {@link #DEFAULT_FONT_SIZE}.
     */
    public static double resolveFontSize() {
        int size = SettingsManager.getInstance().getGlobal().getInt(ProgramSettings.KEY_TERMINAL_FONT_SIZE);
        return size > 0 ? size : DEFAULT_FONT_SIZE;
    }

    @Override
    public Font getTerminalFont() {
        return Font.font(resolveFontFamily(), getTerminalFontSize());
    }

    @Override
    public float getTerminalFontSize() {
        return (float) resolveFontSize();
    }

    @Override
    public TerminalColor getDefaultForeground() {
        return FOREGROUND;
    }

    @Override
    public TerminalColor getDefaultBackground() {
        return BACKGROUND;
    }

    /**
     * {@code JediTermFxWidget} reads the *deprecated* {@code getDefaultStyle()} directly to seed its
     * {@code StyleState} (not the two split getters above) - without this override it silently falls back to the
     * library's hardcoded black-on-white default, which is what made the cursor/selection render black in dark mode.
     */
    @SuppressWarnings("deprecation")
    @Override
    public TextStyle getDefaultStyle() {
        return new TextStyle(FOREGROUND, BACKGROUND);
    }
}
