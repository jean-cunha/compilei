package com.example.linha.vnc;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

/**
 * Mostra a tela virtual do Linux e repassa toques e teclas para ela.
 *
 * <p>Modo touchpad (padrão): o dedo move um cursor, um toque clica, dois dedos
 * rolam, a pinça dá zoom e dois dedos parados dão o clique direito. Modo toque
 * direto: toque = clique onde o dedo está; arrastar = arrastar com o botão
 * apertado. O teclado do celular digita na janela que estiver em foco.</p>
 */
public class VncView extends View {

    // Teclas especiais do X11 (keysyms)
    private static final int XK_BACKSPACE = 0xff08;
    private static final int XK_TAB = 0xff09;
    private static final int XK_RETURN = 0xff0d;
    private static final int XK_ESCAPE = 0xff1b;
    private static final int XK_LEFT = 0xff51;
    private static final int XK_UP = 0xff52;
    private static final int XK_RIGHT = 0xff53;
    private static final int XK_DOWN = 0xff54;
    private static final int XK_DELETE = 0xffff;

    private VncClient client;
    private Bitmap frame;
    private final RectF dest = new RectF();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String message = "";

    private static final float MAX_ZOOM = 5f;
    private static final long PRESS_DELAY_MS = 150;

    private float zoom = 1f;
    private float panX;
    private float panY;
    private final ScaleGestureDetector scaleDetector;
    private final int touchSlop;
    private boolean gesture;
    private boolean pressed;
    private float downX;
    private float downY;
    private long downTime;
    private float lastFocusX;
    private float lastFocusY;

    // Modo touchpad
    private static final long RIGHT_CLICK_MS = 250;
    private boolean touchpad = true;
    private boolean cursorInit;
    private float cursorX;
    private float cursorY;
    private final float density;
    private final Paint cursorFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cursorPath = new Path();
    private boolean moved;
    private boolean dragCandidate;
    private float tpLastX;
    private float tpLastY;
    private long tpLastTime;
    private long lastTapTime = -1;
    private float lastTapX;
    private float lastTapY;
    private int twoMode = Touchpad.UNDECIDED;
    private float twoStartSpan;
    private float twoStartFocusX;
    private float twoStartFocusY;
    private long twoDownTime;
    private float scrollAcc;

    public VncView(Context context) {
        this(context, null);
    }

    public VncView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setFocusable(true);
        setFocusableInTouchMode(true);
        textPaint.setColor(Color.LTGRAY);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        density = getResources().getDisplayMetrics().density;
        cursorFill.setStyle(Paint.Style.FILL);
        cursorFill.setColor(Color.WHITE);
        cursorStroke.setStyle(Paint.Style.STROKE);
        cursorStroke.setColor(Color.BLACK);
        cursorStroke.setStrokeWidth(1.5f * density);
        cursorStroke.setStrokeJoin(Paint.Join.ROUND);
        // Seta de 7 pontos, com a ponta em (0, 0); 18 dp de altura.
        float[][] pts = {{0, 0}, {0, 16}, {4, 12.5f}, {7, 19}, {9.5f, 18}, {6.5f, 11.5f}, {11.5f, 11.5f}};
        for (int i = 0; i < pts.length; i++) {
            float px = pts[i][0] * density;
            float py = pts[i][1] * density;
            if (i == 0) {
                cursorPath.moveTo(px, py);
            } else {
                cursorPath.lineTo(px, py);
            }
        }
        cursorPath.close();
        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector d) {
                        if (touchpad && twoMode != Touchpad.PINCH) {
                            return true; // dois dedos rolando ou ainda sem decidir: sem zoom
                        }
                        VncView.this.onScale(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                        return true;
                    }
                });
        // Sem isto, dois toques rápidos (um duplo clique na janela) dariam zoom.
        scaleDetector.setQuickScaleEnabled(false);
    }

    /** Liga a view a um cliente (ou desliga, com {@code null}). */
    public void setClient(VncClient client) {
        this.client = client;
        postInvalidate();
    }

    /** Texto mostrado enquanto não há imagem (ex.: "Iniciando a tela..."). */
    public void setMessage(String message) {
        this.message = message;
        postInvalidate();
    }

    /** Chamado quando chega imagem nova. Pode vir de qualquer thread. */
    public void onFrame() {
        postInvalidate();
    }

    /** Liga (padrão) ou desliga o modo touchpad; desligado, o toque clica onde o dedo está. */
    public void setTouchpadMode(boolean on) {
        if (touchpad != on) {
            releasePressed();
        }
        touchpad = on;
        gesture = false;
        pressed = false;
        invalidate();
    }

    public boolean isTouchpadMode() {
        return touchpad;
    }

    public void showKeyboard() {
        requestFocus();
        InputMethodManager imm =
                (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    // ------------------------------------------------------------- desenho

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Color.rgb(30, 30, 30));
        VncClient c = client;
        if (c != null) {
            frame = c.copyFrame(frame);
        }
        if (c == null || frame == null) {
            canvas.drawText(message, getWidth() / 2f, getHeight() / 2f, textPaint);
            return;
        }
        updateDest(frame.getWidth(), frame.getHeight());
        canvas.drawBitmap(frame, null, dest, paint);
        if (touchpad) {
            if (!cursorInit) {
                cursorX = frame.getWidth() / 2f;
                cursorY = frame.getHeight() / 2f;
                cursorInit = true;
            }
            cursorX = Math.max(0, Math.min(frame.getWidth() - 1, cursorX));
            cursorY = Math.max(0, Math.min(frame.getHeight() - 1, cursorY));
            float vx = dest.left + cursorX * dest.width() / frame.getWidth();
            float vy = dest.top + cursorY * dest.height() / frame.getHeight();
            canvas.save();
            canvas.translate(vx, vy);
            canvas.drawPath(cursorPath, cursorFill);
            canvas.drawPath(cursorPath, cursorStroke);
            canvas.restore();
        }
    }

    /**
     * Calcula onde a tela aparece: inteira e centralizada com zoom 1; com
     * zoom maior, deslocada por {@code panX/panY}, sem deixar sobrar borda.
     */
    private void updateDest(int frameW, int frameH) {
        float fit = Math.min(getWidth() / (float) frameW, getHeight() / (float) frameH);
        float w = frameW * fit * zoom;
        float h = frameH * fit * zoom;
        panX = clampPan(panX, w, getWidth());
        panY = clampPan(panY, h, getHeight());
        float left = (getWidth() - w) / 2f + panX;
        float top = (getHeight() - h) / 2f + panY;
        dest.set(left, top, left + w, top + h);
    }

    /** Limita o deslocamento para a imagem não sair da área visível. */
    private static float clampPan(float pan, float size, float view) {
        if (size <= view) {
            return 0;
        }
        float max = (size - view) / 2f;
        return Math.max(-max, Math.min(max, pan));
    }

    /** Volta a mostrar a tela inteira. */
    public void resetZoom() {
        zoom = 1f;
        panX = 0;
        panY = 0;
        invalidate();
    }

    private void onScale(float factor, float focusX, float focusY) {
        float old = zoom;
        zoom = Math.max(1f, Math.min(MAX_ZOOM, zoom * factor));
        float applied = zoom / old;
        // Mantém parado o ponto entre os dedos.
        float cx = getWidth() / 2f + panX;
        float cy = getHeight() / 2f + panY;
        panX += (focusX - cx) * (1 - applied);
        panY += (focusY - cy) * (1 - applied);
        invalidate();
    }

    // ------------------------------------------------------------- toque

    /*
     * Um dedo = mouse (toque é clique, arrastar é arrastar com o botão
     * apertado). Dois dedos = zoom com pinça e mover a imagem; nesse caso o
     * mouse não recebe nada. Para separar os dois, o botão só é apertado
     * quando o dedo se move, demora um pouco ou sai da tela.
     */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return touchpad ? onTouchPad(event) : onTouchDirect(event);
    }

    private boolean onTouchDirect(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                requestFocus();
                gesture = false;
                pressed = false;
                downX = event.getX();
                downY = event.getY();
                downTime = event.getEventTime();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (pressed) {
                    sendMouse(event.getX(0), event.getY(0), 0);
                    pressed = false;
                }
                gesture = true;
                lastFocusX = focusX(event);
                lastFocusY = focusY(event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (gesture) {
                    if (event.getPointerCount() >= 2) {
                        float fx = focusX(event);
                        float fy = focusY(event);
                        panX += fx - lastFocusX;
                        panY += fy - lastFocusY;
                        lastFocusX = fx;
                        lastFocusY = fy;
                        invalidate();
                    }
                } else {
                    if (!pressed && (Math.hypot(event.getX() - downX, event.getY() - downY) > touchSlop
                            || event.getEventTime() - downTime > PRESS_DELAY_MS)) {
                        sendMouse(downX, downY, 0); // leva o mouse até o ponto antes de clicar
                        sendMouse(downX, downY, VncClient.BUTTON_LEFT);
                        pressed = true;
                    }
                    if (pressed) {
                        sendMouse(event.getX(), event.getY(), VncClient.BUTTON_LEFT);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                // O dedo que fica vira a nova referência para mover.
                int remaining = event.getActionIndex() == 0 ? 1 : 0;
                lastFocusX = event.getX(remaining);
                lastFocusY = event.getY(remaining);
                break;
            case MotionEvent.ACTION_UP:
                if (!gesture) {
                    if (!pressed) {
                        sendMouse(downX, downY, 0);
                        sendMouse(downX, downY, VncClient.BUTTON_LEFT);
                    }
                    sendMouse(event.getX(), event.getY(), 0);
                    performClick();
                }
                pressed = false;
                break;
            case MotionEvent.ACTION_CANCEL:
                if (pressed) {
                    sendMouse(event.getX(), event.getY(), 0);
                }
                pressed = false;
                break;
            default:
                break;
        }
        return true;
    }

    // ------------------------------------------------------------- touchpad

    /** Manda o mouse para um ponto da tela do Linux (pixels dela). */
    private void sendFb(float fbX, float fbY, int buttons) {
        VncClient c = client;
        if (c == null || !c.isConnected()) {
            return;
        }
        int x = Math.max(0, Math.min(c.getWidth() - 1, Math.round(fbX)));
        int y = Math.max(0, Math.min(c.getHeight() - 1, Math.round(fbY)));
        c.sendPointer(x, y, buttons);
    }

    /** Aperta e solta um botão no cursor. */
    private void clickAtCursor(int button) {
        sendFb(cursorX, cursorY, button);
        sendFb(cursorX, cursorY, 0);
    }

    private void releasePressed() {
        if (pressed) {
            sendFb(cursorX, cursorY, 0);
            pressed = false;
        }
    }

    private boolean onTouchPad(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        VncClient c = client;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                requestFocus();
                gesture = false;
                pressed = false;
                moved = false;
                downX = event.getX();
                downY = event.getY();
                downTime = event.getEventTime();
                tpLastX = downX;
                tpLastY = downY;
                tpLastTime = downTime;
                // Segundo toque logo depois do primeiro, e arrastando: arrasta com o botão apertado.
                dragCandidate = lastTapTime >= 0
                        && downTime - lastTapTime <= Touchpad.DOUBLE_TAP_GAP_MS
                        && Math.hypot(downX - lastTapX, downY - lastTapY) <= touchSlop * 4;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                releasePressed();
                if (!gesture && event.getPointerCount() == 2) {
                    twoMode = Touchpad.UNDECIDED;
                    twoStartSpan = Math.max(1f, span(event));
                    twoStartFocusX = focusX(event);
                    twoStartFocusY = focusY(event);
                    twoDownTime = event.getEventTime();
                    scrollAcc = 0;
                    lastFocusX = twoStartFocusX;
                    lastFocusY = twoStartFocusY;
                }
                gesture = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (gesture) {
                    if (event.getPointerCount() >= 2) {
                        twoFingerMove(event);
                    }
                } else if (c != null && c.isConnected() && dest.width() > 0) {
                    if (!moved && Math.hypot(event.getX() - downX, event.getY() - downY) > touchSlop) {
                        moved = true;
                    }
                    if (moved) {
                        float dx = event.getX() - tpLastX;
                        float dy = event.getY() - tpLastY;
                        long dt = Math.max(1, event.getEventTime() - tpLastTime);
                        float speed = (float) Math.hypot(dx, dy) / density / dt;
                        float[] p = Touchpad.move(cursorX, cursorY, dx, dy, Touchpad.gain(speed),
                                dest.width() / c.getWidth(), c.getWidth(), c.getHeight());
                        cursorX = p[0];
                        cursorY = p[1];
                        if (dragCandidate && !pressed) {
                            pressed = true;
                        }
                        sendFb(cursorX, cursorY, pressed ? VncClient.BUTTON_LEFT : 0);
                        followCursor();
                        tpLastX = event.getX();
                        tpLastY = event.getY();
                        tpLastTime = event.getEventTime();
                        invalidate();
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (twoMode == Touchpad.UNDECIDED && event.getPointerCount() == 2
                        && event.getEventTime() - twoDownTime <= RIGHT_CLICK_MS) {
                    clickAtCursor(VncClient.BUTTON_RIGHT);
                    twoMode = Touchpad.SCROLL; // já tratado: não clica de novo
                }
                int remaining = event.getActionIndex() == 0 ? 1 : 0;
                lastFocusX = event.getX(remaining);
                lastFocusY = event.getY(remaining);
                break;
            case MotionEvent.ACTION_UP:
                if (!gesture) {
                    if (pressed) {
                        releasePressed();
                        lastTapTime = -1;
                    } else if (!moved && Touchpad.isTap(event.getEventTime() - downTime,
                            (float) Math.hypot(event.getX() - downX, event.getY() - downY), touchSlop)) {
                        clickAtCursor(VncClient.BUTTON_LEFT);
                        lastTapTime = event.getEventTime();
                        lastTapX = event.getX();
                        lastTapY = event.getY();
                        performClick();
                    } else {
                        lastTapTime = -1;
                    }
                } else {
                    lastTapTime = -1;
                }
                gesture = false;
                break;
            case MotionEvent.ACTION_CANCEL:
                releasePressed();
                gesture = false;
                break;
            default:
                break;
        }
        return true;
    }

    private void twoFingerMove(MotionEvent event) {
        float fx = focusX(event);
        float fy = focusY(event);
        if (twoMode == Touchpad.UNDECIDED) {
            float ratio = span(event) / twoStartSpan;
            float move = (float) Math.hypot(fx - twoStartFocusX, fy - twoStartFocusY);
            twoMode = Touchpad.classifyTwoFinger(ratio, move, touchSlop);
            if (twoMode == Touchpad.SCROLL) {
                lastFocusY = fy; // a rolagem conta daqui para a frente
                lastFocusX = fx;
            }
        }
        if (twoMode == Touchpad.PINCH) {
            panX += fx - lastFocusX;
            panY += fy - lastFocusY;
            invalidate();
        } else if (twoMode == Touchpad.SCROLL) {
            scrollAcc += fy - lastFocusY;
            float step = Touchpad.WHEEL_STEP_DP * density;
            int steps = Touchpad.wheelSteps(scrollAcc, step);
            if (steps != 0) {
                int button = steps > 0 ? VncClient.BUTTON_WHEEL_UP : VncClient.BUTTON_WHEEL_DOWN;
                for (int i = 0; i < Math.abs(steps); i++) {
                    clickAtCursor(button);
                }
                scrollAcc -= steps * step;
            }
            if (zoom > 1f) {
                panX += fx - lastFocusX;
                invalidate();
            }
        }
        lastFocusX = fx;
        lastFocusY = fy;
    }

    /** Com zoom, move a imagem para o cursor não sair da área visível. */
    private void followCursor() {
        VncClient c = client;
        if (zoom <= 1f || c == null || c.getWidth() <= 0 || dest.width() <= 0) {
            return;
        }
        float vx = dest.left + cursorX * dest.width() / c.getWidth();
        float vy = dest.top + cursorY * dest.height() / c.getHeight();
        panX = Touchpad.followPan(panX, vx, getWidth(), getWidth() * 0.15f);
        panY = Touchpad.followPan(panY, vy, getHeight(), getHeight() * 0.15f);
    }

    private static float span(MotionEvent e) {
        return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
    }

    private static float focusX(MotionEvent e) {
        return (e.getX(0) + e.getX(1)) / 2f;
    }

    private static float focusY(MotionEvent e) {
        return (e.getY(0) + e.getY(1)) / 2f;
    }

    /** Converte um ponto da view para a tela do Linux e manda o mouse. */
    private void sendMouse(float viewX, float viewY, int buttons) {
        VncClient c = client;
        if (c == null || !c.isConnected() || dest.width() <= 0) {
            return;
        }
        int x = Math.round((viewX - dest.left) / dest.width() * c.getWidth());
        int y = Math.round((viewY - dest.top) / dest.height() * c.getHeight());
        x = Math.max(0, Math.min(c.getWidth() - 1, x));
        y = Math.max(0, Math.min(c.getHeight() - 1, y));
        c.sendPointer(x, y, buttons);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // ------------------------------------------------------------- teclado

    @Override
    public boolean onCheckIsTextEditor() {
        return true;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
        return new BaseInputConnection(this, false) {
            @Override
            public boolean commitText(CharSequence text, int newCursorPosition) {
                typeText(text);
                return true;
            }

            @Override
            public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                for (int i = 0; i < Math.max(1, beforeLength); i++) {
                    typeKeysym(XK_BACKSPACE);
                }
                return true;
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    handleKey(event);
                }
                return true;
            }
        };
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return super.onKeyDown(keyCode, event);
        }
        return handleKey(event) || super.onKeyDown(keyCode, event);
    }

    private boolean handleKey(KeyEvent event) {
        int keysym;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DEL:
                keysym = XK_BACKSPACE;
                break;
            case KeyEvent.KEYCODE_FORWARD_DEL:
                keysym = XK_DELETE;
                break;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                keysym = XK_RETURN;
                break;
            case KeyEvent.KEYCODE_TAB:
                keysym = XK_TAB;
                break;
            case KeyEvent.KEYCODE_ESCAPE:
                keysym = XK_ESCAPE;
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                keysym = XK_LEFT;
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                keysym = XK_RIGHT;
                break;
            case KeyEvent.KEYCODE_DPAD_UP:
                keysym = XK_UP;
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                keysym = XK_DOWN;
                break;
            default:
                int ch = event.getUnicodeChar();
                if (ch == 0) {
                    return false;
                }
                typeText(new String(Character.toChars(ch)));
                return true;
        }
        typeKeysym(keysym);
        return true;
    }

    private void typeText(CharSequence text) {
        for (int i = 0; i < text.length(); ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            if (cp == '\n') {
                typeKeysym(XK_RETURN);
            } else {
                // Latin-1 usa o próprio código; o resto do Unicode, 0x01000000 + código.
                typeKeysym(cp < 0x100 ? cp : 0x01000000 | cp);
            }
        }
    }

    private void typeKeysym(int keysym) {
        VncClient c = client;
        if (c != null) {
            c.typeKey(keysym);
        }
    }
}
