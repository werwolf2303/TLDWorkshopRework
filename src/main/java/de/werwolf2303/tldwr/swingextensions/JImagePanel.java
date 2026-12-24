/*
 * Copyright [2023-2025] [Gianluca Beil]
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.werwolf2303.tldwr.swingextensions;

import de.werwolf2303.tldwr.PublicValues;
import org.apache.commons.io.IOUtils;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

public class JImagePanel extends JPanel {
    private BufferedImage image = null;
    private byte[] imagebytes;
    private SVGImageRecalculate recalculate = null;
    private String rad = "";

    @FunctionalInterface
    public interface SVGImageRecalculate {
        byte[] svgImageRecalculate();
    }

    void refresh() {
        try {
            if(recalculate == null && imagebytes != null) {
                image = ImageIO.read(new ByteArrayInputStream(imagebytes));
            }
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
        this.repaint();
    }

    public void setImage(InputStream inputStream) {
        try {
            imagebytes = IOUtils.toByteArray(inputStream);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
        refresh();
    }

    public void clear() {
        imagebytes = null;
        image = null;
        scaled = null;
        scaledSource = null;
        repaint();
    }

    // The picture scaled for the current size, so repainting doesn't scale it again
    BufferedImage scaled;
    private BufferedImage scaledSource;

    /** Scales in steps of at most half, which keeps the quality of a smooth scale but is a lot faster */
    static BufferedImage scale(BufferedImage source, int width, int height) {
        BufferedImage current = source;
        int currentWidth = source.getWidth();
        int currentHeight = source.getHeight();
        while (currentWidth > width || currentHeight > height) {
            int nextWidth = Math.max(width, currentWidth / 2);
            int nextHeight = Math.max(height, currentHeight / 2);
            current = resize(current, nextWidth, nextHeight, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            currentWidth = nextWidth;
            currentHeight = nextHeight;
        }
        if (currentWidth < width || currentHeight < height) {
            current = resize(current, width, height, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        }
        return current;
    }

    private static BufferedImage resize(BufferedImage source, int width, int height, Object interpolation) {
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return result;
    }

    private void drawImage(Graphics graphics, BufferedImage image) {
        int desiredWidth = this.getWidth();
        int desiredHeight = this.getHeight();
        if (desiredWidth < 1 || desiredHeight < 1) return;
        double originalAspectRatio = (double) image.getWidth() / image.getHeight();
        double desiredAspectRatio = (double) desiredWidth / desiredHeight;
        int newWidth, newHeight;
        int xOffset, yOffset;
        if (originalAspectRatio > desiredAspectRatio) {
            newWidth = desiredWidth;
            newHeight = Math.max(1, (int) (desiredWidth / originalAspectRatio));
            xOffset = 0;
            yOffset = (desiredHeight - newHeight) / 2;
        } else {
            newWidth = Math.max(1, (int) (desiredHeight * originalAspectRatio));
            newHeight = desiredHeight;
            xOffset = (desiredWidth - newWidth) / 2;
            yOffset = 0;
        }
        if (scaled == null || scaledSource != image || scaled.getWidth() != newWidth || scaled.getHeight() != newHeight) {
            scaled = scale(image, newWidth, newHeight);
            scaledSource = image;
        }
        graphics.drawImage(scaled, xOffset, yOffset, null);
    }

    @Override
    public void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (image == null && recalculate == null) {
            return;
        }else if(recalculate != null) {
            try {
                byte[] newBytes = recalculate.svgImageRecalculate();
                if(newBytes != null && newBytes.length > 0) {
                    image = ImageIO.read(new ByteArrayInputStream(newBytes));
                }
            } catch (IOException e) {
                PublicValues.logException("Failed recalculating panel image", e);
                return;
            }
        }
        if (!(rad.isEmpty())) {
            Graphics2D graphics2D = (Graphics2D) g;
            if(graphics2D != null) graphics2D.rotate(Double.parseDouble(rad), (float) this.getWidth() / 2, (float) this.getHeight() / 2);
        }
        drawImage(g, image);
    }
}
