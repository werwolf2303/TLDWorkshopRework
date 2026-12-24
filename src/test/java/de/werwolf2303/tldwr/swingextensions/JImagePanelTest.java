package de.werwolf2303.tldwr.swingextensions;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class JImagePanelTest {
    private static BufferedImage picture(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image;
    }

    private static JImagePanel panel(BufferedImage image, int width, int height) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        JImagePanel panel = new JImagePanel();
        panel.setSize(width, height);
        panel.setImage(new ByteArrayInputStream(out.toByteArray()));
        return panel;
    }

    @Test
    void scalesDownToTheRequestedSize() {
        BufferedImage scaled = JImagePanel.scale(picture(1920, 1080, Color.RED), 99, 56);
        assertEquals(99, scaled.getWidth());
        assertEquals(56, scaled.getHeight());
        assertEquals(Color.RED.getRGB(), scaled.getRGB(50, 28));
    }

    @Test
    void scalesUpToTheRequestedSize() {
        BufferedImage scaled = JImagePanel.scale(picture(10, 10, Color.BLUE), 99, 99);
        assertEquals(99, scaled.getWidth());
        assertEquals(Color.BLUE.getRGB(), scaled.getRGB(50, 50));
    }

    @Test
    void scalesOnlyOncePerSize() throws Exception {
        JImagePanel panel = panel(picture(800, 800, Color.GREEN), 99, 99);
        BufferedImage target = new BufferedImage(99, 99, BufferedImage.TYPE_INT_ARGB);

        panel.paint(target.getGraphics());
        BufferedImage first = panel.scaled;
        panel.paint(target.getGraphics());
        assertNotNull(first);
        assertSame(first, panel.scaled);
        assertEquals(Color.GREEN.getRGB(), target.getRGB(50, 50));

        panel.setSize(200, 200);
        panel.paint(new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB).getGraphics());
        assertNotSame(first, panel.scaled);
        assertEquals(200, panel.scaled.getWidth());
    }

    @Test
    void survivesEmptyPanelsAndCleared() throws Exception {
        JImagePanel panel = panel(picture(50, 50, Color.BLACK), 0, 0);
        panel.paint(new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).getGraphics());
        assertNull(panel.scaled);

        panel.setSize(10, 10);
        panel.clear();
        panel.paint(new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).getGraphics());
        assertNull(panel.scaled);
    }
}
