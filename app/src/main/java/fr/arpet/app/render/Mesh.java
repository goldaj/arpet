package fr.arpet.app.render;

import android.opengl.GLES20;

/** Immutable geometry uploaded once per GL context, shared by all draws of a part. */
final class Mesh {
    private static final int STRIDE = FurGeometry.FLOATS_PER_VERTEX * 4;
    private final int buffer, count;

    Mesh(float[] vertices) {
        count = vertices.length / FurGeometry.FLOATS_PER_VERTEX;
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        buffer = id[0];
        if (buffer == 0) throw new IllegalStateException("Buffer GL indisponible");
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertices.length * 4, Gl.buffer(vertices), GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    void draw(int pos, int normal, int shade) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer);
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, STRIDE, 0);
        GLES20.glVertexAttribPointer(normal, 3, GLES20.GL_FLOAT, false, STRIDE, 3 * 4);
        GLES20.glVertexAttribPointer(shade, 1, GLES20.GL_FLOAT, false, STRIDE, 6 * 4);
        GLES20.glEnableVertexAttribArray(pos);
        GLES20.glEnableVertexAttribArray(normal);
        GLES20.glEnableVertexAttribArray(shade);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count);
        GLES20.glDisableVertexAttribArray(pos);
        GLES20.glDisableVertexAttribArray(normal);
        GLES20.glDisableVertexAttribArray(shade);
        // Camera, grid and shadow use client buffers.
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }
}
