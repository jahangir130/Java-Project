package com.morsestudio.ui;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.AlphaComposite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;

/** A lightweight Swing container that fades its children in after navigation. */
final class FadePanel extends JPanel {
    private float childOpacity = 1f;
    private Timer animation;

    FadePanel(LayoutManager layout) {
        super(layout);
    }

    void fadeIn() {
        if (animation != null && animation.isRunning()) animation.stop();
        childOpacity = 0f;
        animation = new Timer(16, event -> {
            childOpacity = Math.min(1f, childOpacity + 0.14f);
            repaint();
            if (childOpacity >= 1f) ((Timer) event.getSource()).stop();
        });
        animation.start();
    }

    @Override protected void paintChildren(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setComposite(AlphaComposite.SrcOver.derive(childOpacity));
        super.paintChildren(g);
        g.dispose();
    }
}
