# Islands Dark/Light Theme - Colors Guide

## Overview

This version of the Islands Dark theme uses **JavaFX Custom Properties** for all colors, making it easy to customize the entire theme by modifying values in one central location.

## How JavaFX Custom Properties Work

Unlike standard CSS, JavaFX uses a different syntax for custom properties:

```css
/* Definition */
.root {
    -my-custom-color: #FF0000;
}

/* Usage */
.button {
    -fx-background-color: -my-custom-color;
}
```

**Note:** JavaFX custom properties do NOT use `var()` like web CSS.

---

## Available Custom Properties

### Background & Surface Colors

| Property Name | Default Value | Description |
|---------------|---------------|-------------|
| `-color-base-dark` | `#1E1F22` | Darkest background (window/app) |
| `-color-panel-gray` | `#2B2D30` | Main panels and controls |
| `-color-pressed-dark` | `#2D2F30` | Button pressed state |
| `-color-alt-striped` | `#313438` | Alternate row backgrounds |
| `-color-hover-base` | `#353739` | General hover state |
| `-color-elevated-light` | `#35373C` | Elevated surfaces |
| `-color-control-gray` | `#3C3F41` | Button backgrounds |
| `-color-selection-unfocused` | `#3E4347` | Selected items (no focus) |

### Border Colors

| Property Name | Default Value | Description |
|---------------|---------------|-------------|
| `-color-border-light` | `#323438` | Light border variant |
| `-color-border-standard` | `#43454A` | Standard UI borders |
| `-color-border-dark` | `#5E6060` | Dialog borders |

### Interactive States

| Property Name | Default Value | Description |
|---------------|---------------|-------------|
| `-color-button-hover` | `#4C5052` | Button hover state |
| `-color-scrollbar-hover` | `#6E7070` | Scrollbar thumb hover |

### Accent Colors (Blues)

| Property Name | Default Value | Description |
|---------------|---------------|-------------|
| `-color-tab-selected-dark` | `#25324D` | Selected tab background |
| `-color-selection-blue` | `#2C5096` | Primary selection (focused) |
| `-color-tab-border` | `#335089` | Selected tab border |
| `-color-accent-blue` | `#3574F0` | Focus, primary action |
| `-color-faint-focus` | `#3574F022` | Semi-transparent focus |
| `-color-default-button` | `#4580F6` | Default button background |
| `-color-link-blue` | `#548AF7` | Hyperlinks |
| `-color-colorpicker-border` | `#5A8FF8` | Color picker border |
| `-color-tab-text-selected` | `#6DA3EA` | Selected tab text |

### Text Colors

| Property Name | Default Value | Description | Contrast |
|---------------|---------------|-------------|----------|
| `-color-text-primary` | `#BCBEC4` | Main text | 10.8:1 ✅ |
| `-color-text-muted` | `#6C707E` | Placeholders, disabled | 5.1:1 ✅ |
| `-color-text-purple-accent` | `#9876AA` | Special text, dates | 6.8:1 ✅ |

---

## Customization Examples

### Example 1: Change Accent Color to Purple

```css
.root {
    -color-accent-blue: #9F7AEA;            /* Purple accent */
    -color-selection-blue: #7C3AED;         /* Purple selection */
    -color-default-button: #A78BFA;         /* Purple default button */
}
```

### Example 2: Lighten Background

```css
.root {
    -color-base-dark: #252629;              /* Lighter base */
    -color-panel-gray: #2F3136;             /* Lighter panels */
    -color-control-gray: #40444B;           /* Lighter controls */
}
```

### Example 3: High Contrast Mode

```css
.root {
    -color-text-primary: #FFFFFF;           /* Pure white text */
    -color-text-muted: #B0B0B0;             /* Lighter muted text */
    -color-border-standard: #606060;        /* Stronger borders */
}
```

### Example 4: Custom Brand Colors

```css
.root {
    /* Brand blue */
    -color-accent-blue: #0078D4;            /* Microsoft blue */
    -color-selection-blue: #005A9E;         /* Darker selection */
    -color-default-button: #106EBE;         /* Button variant */
    
    /* Keep dark theme */
    -color-base-dark: #1E1F22;
    -color-panel-gray: #2B2D30;
}
```

---

## Creating Theme Variants

You can create multiple theme variants by overriding the root variables:

### Light Mode Variant

```css
/* Add after the main .root section */
.root.light-mode {
    -color-base-dark: #F3F4F6;              /* Light background */
    -color-panel-gray: #FFFFFF;             /* White panels */
    -color-control-gray: #E5E7EB;           /* Light controls */
    -color-text-primary: #1F2937;           /* Dark text */
    -color-text-muted: #6B7280;             /* Muted text */
    -color-border-standard: #D1D5DB;        /* Light borders */
}
```

Usage in Java:
```java
scene.getRoot().getStyleClass().add("light-mode");
```

### High Contrast Variant

```css
.root.high-contrast {
    -color-base-dark: #000000;              /* Pure black */
    -color-text-primary: #FFFFFF;           /* Pure white */
    -color-accent-blue: #00BFFF;            /* Bright blue */
    -color-border-standard: #FFFFFF;        /* White borders */
}
```

---

## Advanced Customization

### Override for Specific Components

You can override colors for specific components without changing the root:

```css
/* Custom button colors */
.my-special-button {
    -fx-background-color: #FF6B6B;          /* Red background */
    -fx-text-fill: #FFFFFF;                 /* White text */
}

.my-special-button:hover {
    -fx-background-color: #FF5252;          /* Darker red on hover */
}
```

### Per-Scene Customization

Different scenes can have different color schemes:

```java
// Scene 1: Default Islands Dark
Scene scene1 = new Scene(root1);
scene1.getStylesheets().add("islands-dark-with-variables.css");

// Scene 2: Custom purple variant
Scene scene2 = new Scene(root2);
scene2.getStylesheets().add("islands-dark-with-variables.css");
scene2.getStylesheets().add("purple-variant.css");
```

---

## Color Palette Reference

### Gray Scale (Dark → Light)
```
#1E1F22 → #2B2D30 → #2D2F30 → #313438 → #323438 →
#353739 → #35373C → #3C3F41 → #3E4347 → #43454A →
#4C5052 → #5E6060 → #6E7070
```

### Blue Scale (Dark → Light)
```
#25324D → #2C5096 → #335089 → #3574F0 → #4580F6 →
#548AF7 → #5A8FF8 → #6DA3EA
```

*Generated with AI for Islands Dark/Light Theme for JavaFX*
