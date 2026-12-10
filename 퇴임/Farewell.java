import javax.swing.*;
import javax.sound.sampled.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@SuppressWarnings("serial")
public class Farewell extends JPanel {
    private static final Color BACKGROUND = new Color(8, 9, 9);
    private static final Color TERMINAL_TEXT = new Color(220, 225, 220);
    private static final Color THANKS_TEXT = new Color(245, 216, 160);
    private static final Color MESSAGE_TEXT = new Color(220, 210, 185);
    private static final String THANKS_COMMAND = ">>> print(\"Thank you, Sensei.\")";
    private static final String ENTER_HINT = "Enter キーで実行";
    private static final String THANKS_MESSAGE = "先生、ありがとうございました。";
    private static final String CMD = ">>> print(\"Hello, World!\")";
    private static final String LETTERS = "helowrd";
    private static final double TYPING_INTERVAL = .075;
    private static final double OUTPUT_AT = 5 + CMD.length() * TYPING_INTERVAL + .35;
    private static final double THANKS_AT = OUTPUT_AT + 2.7;
    private static final double TURN_AT = 8;
    private static final double BOUQUET_STILL_AT = 16.8;
    private static final double MESSAGE_AT = 17;
    private static final double MESSAGE_FADE_SECONDS = 3;
    private static final String[] HEX = {
        "6e243b", "ba4760", "ef8b9a", "ffd0c9", "8e6740", "c99d65", "f5d5a1", "fff1d4",
        "71364e", "a75b80", "df91b5", "f7c9d9", "315b42", "527f52", "8caa69", "254d3c",
        "477a53", "81a46a", "756449", "a58b62", "d0b88a", "e4d1a5", "b99148", "f5d48b",
        "fff0b4"
    };

    private static final class Point {
        final double x, y, z, sin, cos;
        final int color, letter;

        Point(double x, double y, double z, int color, Random random) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
            letter = random.nextInt(LETTERS.length());
            double angle = random.nextDouble() * 6.283;
            sin = Math.sin(angle);
            cos = Math.cos(angle);
            random.nextDouble(); // Keep the original seeded point sequence.
        }
    }

    private final ExecutorService renderWorker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "bouquet-render");
        thread.setDaemon(true);
        return thread;
    });
    private final BouquetRenderer renderer;
    private final Font messageFont = japaneseFont();
    private Clip[] clicks = new Clip[0];
    private int clickIndex;

    // Playback state and both buffer references are owned by the Swing event thread.
    private long start, scene;
    private double elapsed;
    private int typedCommand, typedThanks;
    private boolean rendering, finalFrameDisplayed;
    private BufferedImage displayed, spare;
    private JFrame frame;

    Farewell() {
        setBackground(BACKGROUND);
        setFocusable(true);
        renderer = new BouquetRenderer(createBouquet());
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0, true), "bloom");
        getActionMap().put("bloom", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (scene == 0 && readyToBloom()) {
                    click();
                    scene = System.nanoTime();
                    tick();
                }
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                switch (event.getKeyCode()) {
                    case KeyEvent.VK_R:
                        restart();
                        break;
                    case KeyEvent.VK_F:
                        GraphicsDevice device = frame.getGraphicsConfiguration().getDevice();
                        device.setFullScreenWindow(device.getFullScreenWindow() == frame ? null : frame);
                        requestFocusInWindow();
                        break;
                    case KeyEvent.VK_ESCAPE:
                        frame.dispose();
                        break;
                }
            }
        });
    }

    private static Point[] createBouquet() {
        Random random = new Random(42);
        ArrayList<Point> points = new ArrayList<>(15_757);
        double[][] flowers = {
            {-.48, -2.18, -.24, .35, 0}, {.11, -2.35, -.35, .37, 1},
            {.63, -2.05, -.25, .32, 2}, {-.92, -1.66, .01, .31, 2},
            {-.31, -1.84, .17, .39, 1}, {.29, -1.93, .11, .40, 0},
            {.91, -1.62, .04, .32, 1}, {-.68, -1.30, .45, .34, 0},
            {-.07, -1.44, .51, .40, 2}, {.57, -1.33, .42, .35, 1},
            {-.32, -1.00, .72, .30, 1}, {.29, -.94, .68, .32, 0}
        };
        for (double[] flower : flowers) {
            double radius = flower[3];
            for (int ring = 0; ring < 5; ring++) {
                int petals = 5 + ring * 2;
                double ringRadius = radius * (.19 + ring * .19);
                for (int petal = 0; petal < petals; petal++) {
                    double angle = petal * 6.283 / petals + ring * 1.21;
                    for (int j = 0; j < 20; j++) {
                        double u = random.nextDouble(), v = random.nextDouble() * 2 - 1;
                        double a = angle + v * (.75 - ring * .06) * Math.sin(Math.PI * u);
                        double r = ringRadius * (.42 + .58 * u);
                        double y = radius * (.24 - ring * .095)
                                 - radius * (.34 * Math.sin(u * Math.PI * .82) + .15 * u * u)
                                 + radius * .12 * v * v;
                        double z = r * Math.sin(a);
                        int tone = Math.min(3, (int) (u * 2.8 + random.nextDouble() * .8));
                        points.add(new Point(flower[0] + r * Math.cos(a), flower[1] + y + z * .85,
                                             flower[2] + z - y * .4, (int) flower[4] * 4 + tone, random));
                    }
                }
            }
            for (int j = 0; j < 43; j++) {
                double t = random.nextDouble(), a = random.nextDouble() * 6.283;
                points.add(new Point(flower[0] * (1 - t) + .045 * Math.cos(a), flower[1] * (1 - t) + 1.8 * t,
                                     flower[2] * (1 - t) + .045 * Math.sin(a), 12 + j % 3, random));
            }
        }

        for (int k = 0; k < 19; k++) {
            double a = k * 2.39996, y = -.9 + random.nextDouble() * 1.6;
            double cos = Math.cos(a), sin = Math.sin(a);
            for (int j = 0; j < 65; j++) {
                double u = random.nextDouble();
                double v = (random.nextDouble() * 2 - 1) * Math.sin(Math.PI * u) * .24;
                double r = .15 + u * 1.05;
                points.add(new Point(cos * r + sin * v, y - u * .6 + v * .3, sin * r - cos * v,
                                     15 + (Math.abs(v) < .025 ? 2 : j % 2), random));
            }
        }
        for (int j = 0; j < 1550; j++) {
            double t = random.nextDouble(), a = random.nextDouble() * 6.283;
            double r = (.12 + 1.13 * t) * (1 + .15 * Math.cos(a * 5));
            points.add(new Point(r * Math.cos(a), 1.85 - 2.12 * t + .22 * Math.sin(a * 3) * t,
                                 r * Math.sin(a), 18 + Math.min(3, (int) (random.nextDouble() * 2 + t * 1.5)), random));
        }

        for (int j = 0; j < 320; j++) {
            double a = random.nextDouble() * 6.283;
            points.add(new Point(.35 * Math.cos(a), .99 + random.nextDouble() * .14,
                                 .35 * Math.sin(a), 22 + j % 3, random));
        }
        for (int side : new int[]{-1, 1}) {
            for (int j = 0; j < 230; j++) {
                double a = random.nextDouble() * 6.283;
                points.add(new Point(side * (.12 + .56 * Math.sin(a / 2)), 1.05 + .23 * Math.sin(a),
                                     .34 + random.nextDouble() * .1, 22 + j % 3, random));
            }
        }
        for (int side : new int[]{-1, 1}) {
            for (int j = 0; j < 150; j++) {
                double u = random.nextDouble(), v = random.nextDouble() - .5;
                points.add(new Point(side * (.1 + .36 * u) + v * .13, 1.08 + .65 * u,
                                     .35 + .12 * Math.sin(u * 4), 22 + j % 3, random));
            }
        }

        for (int k = 0; k < 24; k++) {
            double a = k * 2.39996, radius = .65 + random.nextDouble() * .65;
            double y = -.65 - random.nextDouble() * 1.45;
            double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
            for (int j = 0; j < 24; j++) {
                double azimuth = random.nextDouble() * 6.283, v = random.nextDouble() * 2 - 1;
                double r = .045 + random.nextDouble() * .035;
                double horizontal = r * Math.sqrt(1 - v * v);
                points.add(new Point(x + horizontal * Math.cos(azimuth), y + r * v,
                                     z + horizontal * Math.sin(azimuth), 7, random));
            }
        }
        return points.toArray(new Point[0]);
    }

    private void startPlayback() {
        renderWorker.execute(renderer::prepare);
        Thread audio = new Thread(this::prepareAudio, "audio-init");
        audio.setDaemon(true);
        audio.start();
        restart();

        Timer timer = new Timer(33, event -> tick());
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                timer.stop();
                renderWorker.shutdown();
                for (Clip clip : clicks) {
                    clip.close();
                }
            }
        });
        timer.start();
    }

    private void restart() {
        start = System.nanoTime();
        scene = 0;
        elapsed = 0;
        typedCommand = 0;
        typedThanks = 0;
        finalFrameDisplayed = false;
        if (displayed != null) {
            spare = displayed;
            displayed = null;
        }
        repaint();
    }

    private void tick() {
        long now = System.nanoTime();
        if (scene == 0) {
            elapsed = (now - start) / 1e9;
            int commandLength = typedLength(elapsed - 5, CMD.length());
            int thanksLength = typedLength(elapsed - THANKS_AT, THANKS_COMMAND.length());
            if (commandLength > typedCommand || thanksLength > typedThanks) {
                click();
            }
            typedCommand = commandLength;
            typedThanks = thanksLength;
            repaint();
            return;
        }
        double previousElapsed = elapsed;
        elapsed = (now - scene) / 1e9;
        if (rendering || getWidth() < 100 || getHeight() < 100) {
            return;
        }

        int width = Math.min(getWidth(), 1000);
        int height = Math.max(1, (int) (getHeight() * (width / (double) getWidth())));
        if (height > 800) {
            width = Math.max(1, width * 800 / height);
            height = 800;
        }
        if (finalFrameDisplayed && displayed.getWidth() == width && displayed.getHeight() == height) {
            if (previousElapsed < MESSAGE_AT + MESSAGE_FADE_SECONDS) {
                repaint();
            }
            return;
        }
        requestFrame(width, height, Math.min(elapsed, BOUQUET_STILL_AT), scene);
    }

    private void requestFrame(int width, int height, double time, long sceneId) {
        BufferedImage reuse = spare;
        spare = null;
        rendering = true;
        renderWorker.execute(() -> {
            BufferedImage finished = null;
            try {
                BufferedImage buffer = reuse;
                if (buffer == null || buffer.getWidth() != width || buffer.getHeight() != height) {
                    buffer = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                }
                renderer.render(buffer, time);
                finished = buffer;
            } finally {
                BufferedImage result = finished;
                SwingUtilities.invokeLater(() -> {
                    rendering = false;
                    if (result == null) {
                        return;
                    }
                    if (scene == sceneId) {
                        spare = displayed;
                        displayed = result;
                        finalFrameDisplayed = time >= BOUQUET_STILL_AT;
                        repaint();
                    } else if (spare == null) {
                        spare = result;
                    }
                });
            }
        });
    }

    private boolean readyToBloom() {
        return typedThanks == THANKS_COMMAND.length();
    }

    private static int typedLength(double time, int limit) {
        return Math.min(limit, Math.max(0, (int) (time / TYPING_INTERVAL)));
    }

    private void prepareAudio() {
        AudioFormat format = new AudioFormat(44100, 16, 1, true, false);
        byte[] data = new byte[3600];
        Random random = new Random();
        for (int i = 0; i < 1800; i++) {
            short value = (short) ((random.nextDouble() * 2 - 1) * 6500 * Math.exp(-i / 220.0));
            data[i * 2] = (byte) value;
            data[i * 2 + 1] = (byte) (value >> 8);
        }
        ArrayList<Clip> available = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            Clip clip = null;
            try {
                clip = AudioSystem.getClip();
                clip.open(format, data, 0, data.length);
                available.add(clip);
            } catch (LineUnavailableException | IllegalArgumentException exception) {
                if (clip != null) {
                    clip.close();
                }
                break;
            }
        }
        Clip[] prepared = available.toArray(new Clip[0]);
        SwingUtilities.invokeLater(() -> {
            if (frame.isDisplayable()) {
                clicks = prepared;
            } else {
                for (Clip clip : prepared) {
                    clip.close();
                }
            }
        });
    }

    private void click() {
        Clip[] available = clicks;
        if (available.length > 0) {
            Clip clip = available[clickIndex];
            clickIndex = (clickIndex + 1) % available.length;
            clip.stop();
            clip.setFramePosition(0);
            clip.start();
        }
    }

    private static double smooth(double q) {
        q = Math.max(0, Math.min(1, q));
        return q * q * (3 - 2 * q);
    }

    private static Font japaneseFont() {
        for (String name : new String[]{"Hiragino Mincho ProN", "Hiragino Sans", "Yu Mincho", "Serif", "Dialog"}) {
            Font font = new Font(name, Font.PLAIN, 24);
            if (font.canDisplayUpTo(THANKS_MESSAGE + ENTER_HINT) == -1) {
                return font;
            }
        }
        return new Font("Dialog", Font.PLAIN, 24);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        int width = getWidth(), height = getHeight();
        if (displayed == null || width < 100 || height < 100) {
            super.paintComponent(graphics);
        }
        if (width < 100 || height < 100) {
            return;
        }

        Graphics2D g = (Graphics2D) graphics.create();
        if (scene == 0) {
            drawTerminal(g, width, height);
        } else if (displayed != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(displayed, 0, 0, width, height, null);
            if (elapsed > MESSAGE_AT) {
                float opacity = (float) smooth((elapsed - MESSAGE_AT) / MESSAGE_FADE_SECONDS);
                g.setComposite(AlphaComposite.SrcOver.derive(opacity));
                g.setFont(messageFont.deriveFont((float) Math.max(15, height / 38)));
                g.setColor(MESSAGE_TEXT);
                int x = width / 2 - g.getFontMetrics().stringWidth(THANKS_MESSAGE) / 2;
                g.drawString(THANKS_MESSAGE, x, (int) (height * .94));
            }
        }
        g.dispose();
    }

    private void drawTerminal(Graphics2D g, int width, int height) {
        g.setColor(TERMINAL_TEXT);
        Font terminalFont = new Font(Font.MONOSPACED, Font.PLAIN, Math.max(17, height / 28));
        int commandWidth = g.getFontMetrics(terminalFont).stringWidth(THANKS_COMMAND);
        int availableWidth = width - 2 * (width / 16) - 13;
        if (commandWidth > availableWidth) {
            terminalFont = terminalFont.deriveFont(terminalFont.getSize2D() * availableWidth / commandWidth);
        }
        g.setFont(terminalFont);
        FontMetrics metrics = g.getFontMetrics();
        int x = width / 16, y = height / 8;
        String text = CMD.substring(0, typedCommand);
        g.drawString(text, x, y);
        if (elapsed > OUTPUT_AT) {
            text = "Hello, World!";
            y += metrics.getHeight() * 2;
            g.drawString(text, x, y);
        }
        if (elapsed > THANKS_AT) {
            text = THANKS_COMMAND.substring(0, typedThanks);
            y += metrics.getHeight() * 2;
            g.setColor(THANKS_TEXT);
            g.drawString(text, x, y);
        }
        if ((int) (elapsed * 2) % 2 == 0) {
            g.fillRect(x + metrics.stringWidth(text) + 3, y - metrics.getAscent(), 10, metrics.getHeight());
        }
        if (readyToBloom()) {
            g.setFont(messageFont.deriveFont(Math.max(9f, terminalFont.getSize2D() * .78f)));
            g.drawString(ENTER_HINT, x, y + metrics.getHeight() * 2);
        }
    }

    private static final class BouquetRenderer {
        private final Point[] points;
        private final int[] heads = new int[48];
        private final int[] next;
        private final Glyph[][][][] glyphs = new Glyph[9][7][25][7];
        private final GlyphMask[][] masks = new GlyphMask[9][7];
        private int stride;
        private final Color[] palette = Arrays.stream(HEX)
            .map(hex -> Color.decode("#" + hex))
            .toArray(Color[]::new);
        private final Color[] looseColors = new Color[121];
        private final Font looseFont = new Font(Font.MONOSPACED, Font.PLAIN, 9);
        private final char[] looseLetters = LETTERS.toCharArray();
        private final double[] looseSin = new double[110];
        private final double[] looseCos = new double[110];

        BouquetRenderer(Point[] points) {
            this.points = points;
            next = new int[points.length];
        }

        void prepare() {
            for (int i = 0; i < looseColors.length; i++) {
                looseColors[i] = new Color(i, i * 4 / 5, i / 2);
            }
            for (int i = 0; i < looseSin.length; i++) {
                looseSin[i] = Math.sin(i * 2.39996);
                looseCos[i] = Math.cos(i * 2.39996);
            }

            for (int size = 4; size <= 12; size++) {
                Font font = new Font(Font.MONOSPACED, Font.PLAIN, size);
                for (int letter = 0; letter < looseLetters.length; letter++) {
                    BufferedImage glyph = new BufferedImage(size + 3, size + 4, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = glyph.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                                       RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g.setFont(font);
                    g.setColor(Color.WHITE);
                    g.drawChars(looseLetters, letter, 1, 0, size);
                    g.dispose();
                    GlyphMask mask = new GlyphMask(glyph);
                    masks[size - 4][letter] = mask;

                    for (int color = 0; color < palette.length; color++) {
                        Color base = palette[color];
                        for (int shade = 2; shade <= 8; shade++) {
                            glyphs[size - 4][shade - 2][color][letter] = new Glyph(mask,
                                base.getRed() * shade / 8, base.getGreen() * shade / 8,
                                base.getBlue() * shade / 8);
                        }
                    }
                }
            }
        }

        void render(BufferedImage surface, double time) {
            int width = surface.getWidth(), height = surface.getHeight();
            int[] pixels = ((DataBufferInt) surface.getRaster().getDataBuffer()).getData();
            Arrays.fill(pixels, BACKGROUND.getRGB());
            if (stride != width) {
                for (GlyphMask[] row : masks) {
                    for (GlyphMask mask : row) {
                        mask.setStride(width);
                    }
                }
                stride = width;
            }
            int centerX = width / 2;
            double centerY = height * .53;
            double angle = time < TURN_AT
                ? .15 + .75 * smooth(time / TURN_AT)
                : .90 * (1 - smooth((time - TURN_AT) / (BOUQUET_STILL_AT - TURN_AT)));
            double cs = Math.cos(angle), sn = Math.sin(angle);
            double scale = Math.min(width / 3.9, height / 5.2);
            double front = 1.95 - 4.8 * smooth(time / 16.0);

            Arrays.fill(heads, -1);
            for (int i = 0; i < points.length; i++) {
                Point p = points[i];
                if (p.y < front - .38) {
                    continue;
                }
                int bin = Math.max(0, Math.min(47, (int) ((p.x * sn + p.z * cs + 3) * 8)));
                next[i] = heads[bin];
                heads[bin] = i;
            }

            for (int head : heads) {
                for (int i = head; i >= 0; i = next[i]) {
                    Point p = points[i];
                    double q = smooth((p.y - front + .38) / .65);
                    if (q < .04) {
                        continue;
                    }
                    double x = p.x, y = p.y, z = p.z;
                    if (q < 1) {
                        double inv = 1 - q;
                        double spin = inv * 4.5;
                        double spread = inv * .32;
                        double shrink = .65 + .35 * q;
                        double sin = Math.sin(spin), cos = Math.cos(spin);
                        x = x * shrink + spread * (p.cos * cos - p.sin * sin);
                        y += inv * .65;
                        z = z * shrink + spread * (p.sin * cos + p.cos * sin);
                    }

                    double xx = x * cs - z * sn, zz = x * sn + z * cs;
                    double yy = y * .98 - zz * .20;
                    zz = zz * .98 + y * .20;
                    double perspective = 6 / Math.max(1, 6 - zz);
                    int size = Math.max(4, Math.min(12, (int) (scale * .037 * perspective)));
                    int shade = Math.max(2, Math.min(8, (int) ((3 + 5 * (zz + 1.6) / 3.2) * (.45 + .55 * q))));
                    glyphs[size - 4][shade - 2][p.color][p.letter].draw(pixels, width, height,
                        (int) (centerX + xx * scale * perspective),
                        (int) (centerY + yy * scale * perspective));
                }
            }
            if (time < BOUQUET_STILL_AT) {
                Graphics2D g = surface.createGraphics();
                drawLooseLetters(g, time, front, scale, centerX, centerY);
                g.dispose();
            }
        }

        private void drawLooseLetters(Graphics2D g, double time, double front, double scale,
                                      int centerX, double centerY) {
            double fade = smooth(time / 1.5) * smooth((BOUQUET_STILL_AT - time) / 1.5);
            double spinSin = Math.sin(time * 1.8), spinCos = Math.cos(time * 1.8);
            double expansion = Math.min(1, .35 + time * .12);
            g.setFont(looseFont);
            for (int i = 0; i < looseSin.length; i++) {
                double u = (i * .61803398875 + time * .32) % 1;
                double radius = (.25 + u * .85) * expansion;
                double sin = looseSin[i] * spinCos + looseCos[i] * spinSin;
                double cos = looseCos[i] * spinCos - looseSin[i] * spinSin;
                double y = front + .7 * u;
                int light = (int) (120 * fade * (1 - u));
                g.setColor(looseColors[light]);
                g.drawChars(looseLetters, i % looseLetters.length, 1,
                            (int) (centerX + cos * radius * scale),
                            (int) (centerY + (y - .12 * sin) * scale));
            }
        }
    }

    private static final class GlyphMask {
        final int width, height;
        final int[] x, y, offsets, alpha, inverseAlpha;

        GlyphMask(BufferedImage image) {
            width = image.getWidth();
            height = image.getHeight();
            int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            int count = 0;
            for (int pixel : pixels) {
                if ((pixel >>> 24) != 0) {
                    count++;
                }
            }
            x = new int[count];
            y = new int[count];
            offsets = new int[count];
            alpha = new int[count];
            inverseAlpha = new int[count];
            for (int i = 0, j = 0; i < pixels.length; i++) {
                int coverage = pixels[i] >>> 24;
                if (coverage != 0) {
                    x[j] = i % width;
                    y[j] = i / width;
                    alpha[j] = coverage;
                    inverseAlpha[j] = 255 - coverage;
                    j++;
                }
            }
        }

        void setStride(int width) {
            for (int i = 0; i < offsets.length; i++) {
                offsets[i] = y[i] * width + x[i];
            }
        }
    }

    private static final class Glyph {
        private static final int RED_BLUE = 0x00ff00ff;
        private final GlyphMask mask;
        private final int[] ink;

        Glyph(GlyphMask mask, int red, int green, int blue) {
            this.mask = mask;
            ink = new int[mask.alpha.length];
            for (int i = 0; i < ink.length; i++) {
                int alpha = mask.alpha[i];
                ink[i] = divideBy255(red * alpha) << 16
                       | divideBy255(green * alpha) << 8
                       | divideBy255(blue * alpha);
            }
        }

        void draw(int[] pixels, int width, int height, int x, int y) {
            if (x >= 0 && y >= 0 && x + mask.width <= width && y + mask.height <= height) {
                int start = y * width + x;
                for (int i = 0; i < ink.length; i++) {
                    blend(pixels, start + mask.offsets[i], i);
                }
            } else {
                for (int i = 0; i < ink.length; i++) {
                    int px = x + mask.x[i];
                    int py = y + mask.y[i];
                    if (px >= 0 && px < width && py >= 0 && py < height) {
                        blend(pixels, py * width + px, i);
                    }
                }
            }
        }

        private void blend(int[] pixels, int index, int i) {
            int inverse = mask.inverseAlpha[i];
            int dest = pixels[index];
            // Round each channel independently while multiplying red and blue together.
            int rb = (dest & RED_BLUE) * inverse + 0x00800080;
            rb = ((rb + ((rb >>> 8) & RED_BLUE)) >>> 8) & RED_BLUE;
            int green = divideBy255(((dest >>> 8) & 0xff) * inverse) << 8;
            pixels[index] = ink[i] + rb + green;
        }

        private static int divideBy255(int value) {
            int rounded = value + 128;
            return (rounded + (rounded >>> 8)) >>> 8;
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("先生へ、感謝を込めて");
            Farewell panel = new Farewell();
            panel.frame = frame;
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setContentPane(panel);
            frame.setSize(1100, 800);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
            panel.startPlayback();
        });
    }
}
