package studio.booger.util.render.batch;

public final class BatchStats {

    private int submittedGlyphs;
    private int submittedImages;
    private int quads;
    private int vertices;
    private int indices;
    private int textures;
    private int drawCalls;

    public void reset() {
        submittedGlyphs = 0;
        submittedImages = 0;
        quads = 0;
        vertices = 0;
        indices = 0;
        textures = 0;
        drawCalls = 0;
    }

    void addGlyph() {
        submittedGlyphs++;
    }

    void addImage() {
        submittedImages++;
    }

    void addQuad() {
        quads++;
        vertices += 4;
        indices += 6;
    }

    void addDrawCall() {
        textures++;
        drawCalls++;
    }

    public void copyFrom(BatchStats other) {
        this.submittedGlyphs = other.submittedGlyphs;
        this.submittedImages = other.submittedImages;
        this.quads = other.quads;
        this.vertices = other.vertices;
        this.indices = other.indices;
        this.textures = other.textures;
        this.drawCalls = other.drawCalls;
    }

    public int submittedGlyphs() {
        return submittedGlyphs;
    }

    public int submittedImages() {
        return submittedImages;
    }

    public int quads() {
        return quads;
    }

    public int vertices() {
        return vertices;
    }

    public int indices() {
        return indices;
    }

    public int textures() {
        return textures;
    }

    public int drawCalls() {
        return drawCalls;
    }

    @Override
    public String toString() {
        return "BatchStats{glyphs=" + submittedGlyphs
                + ", images=" + submittedImages
                + ", quads=" + quads
                + ", vertices=" + vertices
                + ", indices=" + indices
                + ", textures=" + textures
                + ", drawCalls=" + drawCalls + '}';
    }
}
