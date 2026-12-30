// 移植自 HamzaLink 的 Glass.kt 和 Frost.kt（Apache-2.0），改写为 Java 并增加深色样式。
package com.carjump;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import androidx.annotation.RequiresApi;

/** 液态玻璃：背景光斑、玻璃片、悬浮在内容上的透镜。 */
final class Glass {
    private Glass() { }

    private static int alpha(int color, float f) {
        int a = Math.min(255, Math.round(Color.alpha(color) * f));
        return (color & 0xFFFFFF) | a << 24;
    }

    private abstract static class Base extends Drawable {
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** 整页背景：柔和的渐变加几团大光斑。本身已经平滑，上面的卡片不需要实时模糊。 */
    static final class Backdrop extends Base {
        /** 每团光的中心和半径，按画面比例。 */
        private static final float[][] SPOTS = {{0.08f, 0.10f, 0.55f}, {0.95f, 0.22f, 0.50f}, {0.62f, 1.00f, 0.55f}, {0.10f, 0.95f, 0.42f}};
        private static final int[] LIGHT = {0xFFC2E4FB, 0xFFE4EEFC, 0xE078CCFA, 0xD0B4BEFF, 0xD096ECDC, 0xB0FFD2DC};
        private static final int[] DARK = {0xFF0E2A48, 0xFF0A1D36, 0x902A86C0, 0x805458C4, 0x781C8690};
        private final int[] colors;
        private final Paint[] paints;

        Backdrop(boolean dark) {
            colors = dark ? DARK : LIGHT;
            paints = new Paint[colors.length - 1];
            for (int i = 0; i < paints.length; i++) paints[i] = new Paint();
        }

        @Override
        protected void onBoundsChange(Rect b) {
            float w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;
            paints[0].setShader(new LinearGradient(0, b.top, w * 0.3f, b.bottom, colors[0], colors[1], Shader.TileMode.CLAMP));
            for (int i = 1; i < paints.length; i++) {
                float[] s = SPOTS[i - 1];
                int c = colors[i + 1];
                paints[i].setShader(new RadialGradient(b.left + w * s[0], b.top + h * s[1], Math.max(w, h) * s[2],
                        new int[]{c, alpha(c, 0.72f), alpha(c, 0.26f), alpha(c, 0)}, new float[]{0, 0.35f, 0.7f, 1}, Shader.TileMode.CLAMP));
            }
        }

        @Override
        public void draw(Canvas canvas) {
            for (Paint p : paints) canvas.drawRect(getBounds(), p);
        }
    }

    /** 一片玻璃：半透明底色，边缘内侧聚光，左上和右下最亮。 */
    static final class Pane extends Base {
        private final int tint;
        private final float radius;
        private final boolean dark;
        private final RectF shape = new RectF(), rim = new RectF();
        private final Path path = new Path();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float r;

        Pane(int tint, float radius, float density, boolean dark) {
            this.tint = tint;
            this.radius = radius;
            this.dark = dark;
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(5 * density);
            glow.setMaskFilter(new BlurMaskFilter(4 * density, BlurMaskFilter.Blur.NORMAL));
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(1.2f * density);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            shape.set(b);
            if (shape.isEmpty()) return;
            r = Math.min(radius, Math.min(shape.width(), shape.height()) / 2);
            path.rewind();
            path.addRoundRect(shape, r, r, Path.Direction.CW);
            rim.set(shape);
            rim.inset(edge.getStrokeWidth() / 2, edge.getStrokeWidth() / 2);
            fill.setShader(new LinearGradient(0, shape.top, 0, shape.bottom, new int[]{alpha(tint, 1.3f), tint, alpha(tint, 1.12f)},
                    new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
            glow.setShader(diagonal(dark ? 0x38 : 0xC0, dark ? 0x08 : 0x30, dark ? 0x24 : 0x90));
            edge.setShader(diagonal(dark ? 0x90 : 0xFF, dark ? 0x20 : 0x78, dark ? 0x68 : 0xF0));
        }

        private Shader diagonal(int start, int middle, int end) {
            int m = Color.argb(middle, 255, 255, 255);
            return new LinearGradient(shape.left, shape.top, shape.right, shape.bottom,
                    new int[]{Color.argb(start, 255, 255, 255), m, m, Color.argb(end, 255, 255, 255)},
                    new float[]{0, 0.35f, 0.65f, 1}, Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            if (shape.isEmpty()) return;
            canvas.drawPath(path, fill);
            canvas.save();
            canvas.clipPath(path);
            canvas.drawPath(path, glow);
            canvas.restore();
            canvas.drawRoundRect(rim, r, r, edge);
        }

        @Override
        public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), r);
            outline.setAlpha(0);
        }
    }

    /** 悬浮玻璃：实时透出 {@code behind}，Android 12 起模糊，13 起边缘像透镜一样折射。更旧的系统用接近不透明的玻璃片。 */
    static final class Lens extends FrameLayout {
        private static final float BLUR_DP = 7, EDGE_DP = 20, POWER_DP = 26;
        /** 靠近边缘处把背后的画面向内弯，带一点色散。 */
        private static final String SHADER = "uniform shader content;"
                + "uniform float2 size; uniform float edge; uniform float power;"
                + "float sd(float2 p) {"
                + "  float r = min(size.x, size.y) * 0.5;"
                + "  float2 q = abs(p - size * 0.5) - size * 0.5 + r;"
                + "  return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;"
                + "}"
                + "half4 main(float2 p) {"
                + "  float t = clamp(1.0 + sd(p) / edge, 0.0, 1.0);"
                + "  float2 n = float2(sd(p + float2(1.0, 0.0)) - sd(p - float2(1.0, 0.0)), sd(p + float2(0.0, 1.0)) - sd(p - float2(0.0, 1.0)));"
                + "  n = n / max(length(n), 0.001);"
                + "  float2 shift = n * t * t * power;"
                + "  half4 c = content.eval(p - shift);"
                + "  c.r = content.eval(p - shift * 1.12).r;"
                + "  c.b = content.eval(p - shift * 0.88).b;"
                + "  half grey = dot(c.rgb, half3(0.30, 0.59, 0.11));"
                + "  c.rgb = clamp(mix(half3(grey), c.rgb, 1.4), half3(0.0), half3(1.0));"
                + "  return c;"
                + "}";

        private final float density = getResources().getDisplayMetrics().density;
        private final Backdrop backdrop;
        private final View behind;
        private final boolean dark;
        private final Object node = Build.VERSION.SDK_INT >= 31 ? new RenderNode("glass") : null;
        private Pane pane;
        private boolean live;

        Lens(Context c, View behind, boolean dark) {
            super(c);
            this.behind = behind;
            this.dark = dark;
            backdrop = new Backdrop(dark);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getHeight() / 2f);
                    o.setAlpha(0.6f);
                }
            });
            setElevation(10 * density);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            pane = null;
            if (Build.VERSION.SDK_INT >= 31 && w > 0 && h > 0) {
                ((RenderNode) node).setPosition(0, 0, w, h);
                ((RenderNode) node).setRenderEffect(effect(w, h));
            }
        }

        @RequiresApi(31)
        private RenderEffect effect(float w, float h) {
            RenderEffect blur = RenderEffect.createBlurEffect(BLUR_DP * density, BLUR_DP * density, Shader.TileMode.CLAMP);
            if (Build.VERSION.SDK_INT < 33) return blur;
            RuntimeShader lens;
            try {
                lens = new RuntimeShader(SHADER);
            } catch (RuntimeException e) {
                return blur; // 个别显卡驱动不认这段着色器，只模糊，不崩溃。
            }
            lens.setFloatUniform("size", w, h);
            lens.setFloatUniform("edge", EDGE_DP * density);
            lens.setFloatUniform("power", POWER_DP * density);
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(lens, "content"), blur);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean seeThrough = Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated();
            if (seeThrough) {
                RenderNode n = (RenderNode) node;
                Canvas into = n.beginRecording();
                try {
                    View root = (View) getParent();
                    into.translate(-getLeft(), -getTop());
                    backdrop.setBounds(0, 0, root.getWidth(), root.getHeight());
                    backdrop.draw(into);
                    into.translate(behind.getLeft() - behind.getScrollX(), behind.getTop() - behind.getScrollY());
                    behind.draw(into);
                } finally {
                    n.endRecording();
                }
                canvas.drawRenderNode(n);
            }
            if (pane == null || live != seeThrough) {
                live = seeThrough;
                int tint = dark ? (live ? 0x7018395C : 0xF0204468) : (live ? 0x5CFFFFFF : 0xECFFFFFF);
                pane = new Pane(tint, getHeight() / 2f, density, dark);
                pane.setBounds(0, 0, getWidth(), getHeight());
            }
            pane.draw(canvas);
        }
    }
}
