package dev.spectronomy.livinglobby.client;

import org.jetbrains.annotations.Nullable;
//? if <26.3 {
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
//?} else {
/*import org.lwjgl.sdl.SDLGamepad;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLStdinc;
*///?}

/**
 * the first gamepad glfw (sdl from 26.x) knows, read straight: the game itself has none, and with Controlify its own
 * handling goes on beside this. the stick is whichever of the two is pushed further
 */
record Pad(boolean y, boolean a, boolean b, float x, float down) {
    static @Nullable Pad test; // the autotest's stand-in: there's no gamepad in a test
    //? if <26.3 {
    private static final GLFWGamepadState STATE = GLFWGamepadState.create();

    static @Nullable Pad read() {
        if (test != null) return test;
        for (int j = GLFW.GLFW_JOYSTICK_1; j <= GLFW.GLFW_JOYSTICK_LAST; j++) {
            if (!GLFW.glfwJoystickIsGamepad(j) || !GLFW.glfwGetGamepadState(j, STATE)) continue;
            float lx = STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X), ly = STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y);
            float rx = STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X), ry = STATE.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y);
            boolean left = lx * lx + ly * ly >= rx * rx + ry * ry;
            return new Pad(STATE.buttons(GLFW.GLFW_GAMEPAD_BUTTON_Y) == InputConstants.PRESS, STATE.buttons(GLFW.GLFW_GAMEPAD_BUTTON_A) == InputConstants.PRESS,
                    STATE.buttons(GLFW.GLFW_GAMEPAD_BUTTON_B) == InputConstants.PRESS, left ? lx : rx, left ? ly : ry);
        }
        return null;
    }
    //?} else {
    /*private static long open; // the gamepad we hold open, 0 for none
    private static boolean tried; // the game doesn't start sdl's gamepads itself: we do, once

    static @Nullable Pad read() {
        if (test != null) return test;
        if ((SDLInit.SDL_WasInit(SDLInit.SDL_INIT_GAMEPAD) & SDLInit.SDL_INIT_GAMEPAD) == 0) {
            if (tried) return null;
            tried = true;
            if (!SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_GAMEPAD)) return null;
        }
        SDLGamepad.SDL_UpdateGamepads();
        if (open != 0 && !SDLGamepad.SDL_GamepadConnected(open)) { SDLGamepad.SDL_CloseGamepad(open); open = 0; }
        if (open == 0) {
            var ids = SDLGamepad.SDL_GetGamepads();
            if (ids == null) return null;
            try { if (ids.hasRemaining()) open = SDLGamepad.SDL_OpenGamepad(ids.get(0)); } finally { SDLStdinc.SDL_free(ids); }
            if (open == 0) return null;
        }
        float lx = axis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFTX), ly = axis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFTY);
        float rx = axis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTX), ry = axis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTY);
        boolean left = lx * lx + ly * ly >= rx * rx + ry * ry;
        // sdl names the face buttons by where they sit: north is y, south a, east b
        return new Pad(SDLGamepad.SDL_GetGamepadButton(open, SDLGamepad.SDL_GAMEPAD_BUTTON_NORTH), SDLGamepad.SDL_GetGamepadButton(open, SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH),
                SDLGamepad.SDL_GetGamepadButton(open, SDLGamepad.SDL_GAMEPAD_BUTTON_EAST), left ? lx : rx, left ? ly : ry);
    }

    private static float axis(int which) { return Math.max(-1, SDLGamepad.SDL_GetGamepadAxis(open, which) / 32767f); }
    *///?}

    /** pushed past the dead zone */
    boolean pushed() { return x * x + down * down > 0.25f; }
}
