package org.rawedit.unitseditor.util;

import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import javafx.stage.Stage;

/**
 * Enables native window snapping behavior for custom title bars.
 * <p>
 * Currently does not work.
 */
@Deprecated
public class WindowSnapHelper {

    /**
     * Enables window snapping for the current platform.
     */
    public static void enableSnapping(Stage stage) {
        if (Platform.isWindows()) {
            enableWindowsSnapping(stage);
        } else if (Platform.isLinux()) {
            enableLinuxSnapping(stage);
        }
    }

    /**
     * Enables Aero Snap on Windows by finding window via title.
     */
    private static void enableWindowsSnapping(Stage stage) {
        try {
            // Get window handle by searching for the window title
            long hwnd = findWindowByTitle(stage.getTitle());

            if (hwnd == 0) {
                System.err.println("Could not find window handle");
                return;
            }

            User32 user32 = User32.INSTANCE;

            // Release mouse capture
            // user32.ReleaseCapture();

            // Trigger native window move
            user32.PostMessage(
                    new WinDef.HWND(new Pointer(hwnd)),
                    WinUser.WM_SYSCOMMAND,
                    new WinDef.WPARAM(0xF012),
                    new WinDef.LPARAM(0)
            );

        } catch (Exception e) {
            System.err.println("Failed to enable Windows snapping: " + e.getMessage());
        }
    }

    /**
     * Finds a window handle by its title on Windows.
     */
    private static long findWindowByTitle(String title) {
        if (title == null || title.isEmpty()) {
            return 0;
        }

        User32 user32 = User32.INSTANCE;
        WinDef.HWND hwnd = user32.FindWindow(null, title);

        return hwnd != null ? Pointer.nativeValue(hwnd.getPointer()) : 0;
    }

    /**
     * Enables window snapping on Linux via X11 and window title lookup.
     */
    private static void enableLinuxSnapping(Stage stage) {
        try {
            long windowId = findX11WindowByTitle(stage.getTitle());

            if (windowId == 0) {
                System.err.println("Could not find X11 window");
                return;
            }

            X11Library x11 = X11Library.INSTANCE;
            Pointer display = x11.XOpenDisplay(null);

            if (display == null) {
                System.err.println("Failed to open X11 display");
                return;
            }

            try {
                // Get current mouse position
                int[] rootX = new int[1];
                int[] rootY = new int[1];
                int[] winX = new int[1];
                int[] winY = new int[1];
                int[] mask = new int[1];
                Pointer[] root = new Pointer[1];
                Pointer[] child = new Pointer[1];

                x11.XQueryPointer(display, windowId, root, child, rootX, rootY,
                        winX, winY, mask);

                // Ungrab pointer
                x11.XUngrabPointer(display, X11Library.CurrentTime);

                // Send move/resize message
                sendMoveResizeMessage(x11, display, windowId, rootX[0], rootY[0]);

                x11.XFlush(display);

            } finally {
                x11.XCloseDisplay(display);
            }

        } catch (Exception e) {
            System.err.println("Failed to enable Linux snapping: " + e.getMessage());
        }
    }

    /**
     * Finds an X11 window by its title.
     */
    private static long findX11WindowByTitle(String title) {
        if (title == null || title.isEmpty()) {
            return 0;
        }

        try {
            X11Library x11 = X11Library.INSTANCE;
            Pointer display = x11.XOpenDisplay(null);

            if (display == null) {
                return 0;
            }

            try {
                Pointer rootWindow = x11.XDefaultRootWindow(display);
                long rootWindowId = Pointer.nativeValue(rootWindow);

                // Search for window with matching title
                return searchWindowRecursive(x11, display, rootWindowId, title);

            } finally {
                x11.XCloseDisplay(display);
            }

        } catch (Exception e) {
            System.err.println("Error finding X11 window: " + e.getMessage());
            return 0;
        }
    }

    /**
     * Recursively searches for a window with the given title.
     */
    private static long searchWindowRecursive(X11Library x11, Pointer display,
                                              long window, String targetTitle) {

        // Get window name
        Pointer[] namePtr = new Pointer[1];
        int result = x11.XFetchName(display, window, namePtr);

        if (result != 0 && namePtr[0] != null) {
            String windowName = namePtr[0].getString(0);
            x11.XFree(namePtr[0]);

            if (targetTitle.equals(windowName)) {
                return window;
            }
        }

        // Get child windows
        Pointer[] root = new Pointer[1];
        Pointer[] parent = new Pointer[1];
        Pointer[] children = new Pointer[1];
        int[] nChildren = new int[1];

        result = x11.XQueryTree(display, window, root, parent, children, nChildren);

        if (result != 0 && children[0] != null) {
            long[] childArray = children[0].getLongArray(0, nChildren[0]);

            for (long child : childArray) {
                long found = searchWindowRecursive(x11, display, child, targetTitle);
                if (found != 0) {
                    x11.XFree(children[0]);
                    return found;
                }
            }

            x11.XFree(children[0]);
        }

        return 0;
    }

    /**
     * Sends _NET_WM_MOVERESIZE message.
     */
    private static void sendMoveResizeMessage(X11Library x11, Pointer display,
                                              long window, int x, int y) {

        X11Library.XClientMessageEvent event = new X11Library.XClientMessageEvent();
        event.type = 33;
        event.serial = 0;
        event.send_event = 1;
        event.display = display;
        event.window = window;

        Pointer atom = x11.XInternAtom(display, "_NET_WM_MOVERESIZE", false);
        event.message_type = atom;
        event.format = 32;

        event.data = new int[5];
        event.data[0] = x;
        event.data[1] = y;
        event.data[2] = 8; // _NET_WM_MOVERESIZE_MOVE
        event.data[3] = 1;
        event.data[4] = 1;

        Pointer rootWindow = x11.XDefaultRootWindow(display);

        x11.XSendEvent(display, Pointer.nativeValue(rootWindow), false,
                (1L << 20) | (1L << 19), event);
    }

    /**
     * X11 library interface.
     */
    private interface X11Library extends com.sun.jna.Library {
        X11Library INSTANCE = Native.load("X11", X11Library.class);

        int CurrentTime = 0;

        Pointer XOpenDisplay(String display);

        void XCloseDisplay(Pointer display);

        Pointer XDefaultRootWindow(Pointer display);

        Pointer XInternAtom(Pointer display, String atomName, boolean onlyIfExists);

        int XFetchName(Pointer display, long window, Pointer[] name);

        int XQueryTree(Pointer display, long window, Pointer[] root, Pointer[] parent,
                       Pointer[] children, int[] nChildren);

        void XFree(Pointer data);

        int XQueryPointer(Pointer display, long window, Pointer[] root, Pointer[] child,
                          int[] rootX, int[] rootY, int[] winX, int[] winY, int[] mask);

        void XUngrabPointer(Pointer display, int time);

        int XSendEvent(Pointer display, long window, boolean propagate,
                       long eventMask, XClientMessageEvent event);

        void XFlush(Pointer display);

        class XClientMessageEvent extends com.sun.jna.Structure {
            public int type;
            public long serial;
            public int send_event;
            public Pointer display;
            public long window;
            public Pointer message_type;
            public int format;
            public int[] data = new int[5];

            @Override
            protected java.util.List<String> getFieldOrder() {
                return java.util.Arrays.asList("type", "serial", "send_event",
                        "display", "window", "message_type", "format", "data");
            }
        }
    }
}