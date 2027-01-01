package name.ulbricht.dlx.ui;

import java.lang.module.ModuleDescriptor;
import java.util.List;
import java.util.Optional;

import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import name.ulbricht.dlx.ui.i18n.Messages;

/// The picture of the splash screen, drawn with shapes so that it is sharp on every screen: three
/// instructions on their way through the five pipeline stages, each one cycle behind the previous
/// one. One cycle is highlighted across all three.
final class SplashPicture extends Pane {

    static final double WIDTH = 500;
    static final double HEIGHT = 333;

    private static final Color BACKGROUND = Color.web("#1E1E1E");
    private static final Color NAME_COLOR = Color.web("#F4F4F4");
    private static final Color SUBTITLE_COLOR = Color.web("#B8B8B8");
    private static final Color STAGE = Color.web("#3A3A3A");
    private static final Color STAGE_TEXT = Color.web("#C8C8C8");
    private static final Color HIGHLIGHT = Color.web("#FF6A00");
    private static final Color VERSION = Color.web("#909090");

    private static final List<String> STAGES = List.of("IF", "ID", "EX", "MEM", "WB");
    private static final int INSTRUCTIONS = 3;
    private static final int HIGHLIGHTED_CYCLE = 4;

    private static final double PIPELINE_X = 40;
    private static final double PIPELINE_Y = 130;
    private static final double STAGE_WIDTH = 54;
    private static final double STAGE_HEIGHT = 40;
    private static final double CYCLE_DISTANCE = 60;
    private static final double INSTRUCTION_DISTANCE = 50;
    private static final double MARGIN = 16;

    // Outlines of the lettering (Open Sans), so that it looks the same on every platform
    private static final String NAME = """
            M75.5 70.2Q75.5 77.4 72.8 82.3Q70 87.1 64.8 89.6Q59.5 92 52.1 92L40 92L40 49.2L53.5 49.2
            Q60.2 49.2 65.1 51.6Q70.1 53.9 72.8 58.6Q75.5 63.3 75.5 70.2ZM66.1 70.4Q66.1 65.7 64.7 62.6
            Q63.3 59.5 60.6 58.1Q57.9 56.6 53.9 56.6L49.1 56.6L49.1 84.5L53 84.5Q59.6 84.5 62.9 81
            Q66.1 77.4 66.1 70.4ZM84.4 92L84.4 49.2L93.5 49.2L93.5 84.5L110.9 84.5L110.9 92L84.4 92ZM152.9 92
            L142.6 92L132.6 75.8L122.7 92L112.9 92L127.1 69.9L113.8 49.2L123.8 49.2L133.1 64.6L142.1 49.2
            L151.9 49.2L138.5 70.4L152.9 92Z
            """;
    private static final String SUBTITLE = """
            M181.5 86.3Q181.5 88.2 180.5 89.5Q179.6 90.9 177.9 91.6Q176.2 92.3 173.9 92.3Q172.7 92.3 171.6 92.2
            Q170.5 92.1 169.6 91.8Q168.7 91.6 168 91.3L168 88.9Q169.1 89.4 170.7 89.8Q172.3 90.1 174 90.1
            Q175.6 90.1 176.7 89.7Q177.8 89.3 178.4 88.5Q179 87.7 179 86.5Q179 85.4 178.5 84.7
            Q178 83.9 176.9 83.3Q175.8 82.7 173.9 82Q172.5 81.5 171.4 81Q170.4 80.4 169.7 79.7
            Q169 78.9 168.6 78Q168.3 77 168.3 75.7Q168.3 74 169.2 72.8Q170 71.6 171.6 70.9
            Q173.1 70.3 175.1 70.3Q176.8 70.3 178.3 70.6Q179.8 70.9 181 71.5L180.2 73.6Q179 73.1 177.7 72.8
            Q176.4 72.5 175.1 72.5Q173.7 72.5 172.7 72.9Q171.8 73.3 171.3 74Q170.8 74.8 170.8 75.8
            Q170.8 76.9 171.3 77.6Q171.8 78.4 172.8 79Q173.9 79.5 175.6 80.2Q177.5 80.9 178.8 81.6
            Q180.1 82.4 180.8 83.5Q181.5 84.6 181.5 86.3ZM187.9 75.9L187.9 92L185.5 92L185.5 75.9L187.9 75.9Z
            M186.7 69.9Q187.3 69.9 187.8 70.3Q188.2 70.7 188.2 71.5Q188.2 72.3 187.8 72.7Q187.3 73.1 186.7 73.1
            Q186.1 73.1 185.7 72.7Q185.3 72.3 185.3 71.5Q185.3 70.7 185.7 70.3Q186.1 69.9 186.7 69.9Z
            M210.5 75.7Q213.1 75.7 214.5 77Q215.8 78.4 215.8 81.5L215.8 92L213.4 92L213.4 81.6
            Q213.4 79.7 212.6 78.7Q211.7 77.7 210.1 77.7Q207.8 77.7 206.7 79Q205.6 80.4 205.6 83L205.6 92
            L203.2 92L203.2 81.6Q203.2 80.3 202.9 79.4Q202.5 78.6 201.7 78.1Q201 77.7 199.9 77.7
            Q198.3 77.7 197.3 78.4Q196.4 79 195.9 80.3Q195.5 81.6 195.5 83.5L195.5 92L193.1 92L193.1 75.9
            L195 75.9L195.4 78.2L195.5 78.2Q196 77.4 196.7 76.8Q197.5 76.2 198.4 76Q199.3 75.7 200.3 75.7
            Q202.1 75.7 203.4 76.3Q204.6 77 205.2 78.4L205.3 78.4Q206.1 77 207.5 76.3Q208.9 75.7 210.5 75.7Z
            M234.1 75.9L234.1 92L232.1 92L231.8 89.8L231.6 89.8Q231.1 90.6 230.3 91.2Q229.5 91.7 228.5 92
            Q227.5 92.3 226.4 92.3Q224.5 92.3 223.2 91.7Q222 91.1 221.3 89.8Q220.7 88.5 220.7 86.5L220.7 75.9
            L223.1 75.9L223.1 86.3Q223.1 88.3 224 89.3Q224.9 90.3 226.8 90.3Q228.6 90.3 229.6 89.6
            Q230.7 88.9 231.2 87.6Q231.6 86.3 231.6 84.4L231.6 75.9L234.1 75.9ZM241.7 92L239.2 92L239.2 69.2
            L241.7 69.2L241.7 92ZM252.8 75.7Q255.7 75.7 257.1 77Q258.5 78.3 258.5 81.1L258.5 92L256.7 92
            L256.2 89.6L256.1 89.6Q255.4 90.5 254.7 91.1Q254 91.7 253 92Q252 92.3 250.7 92.3
            Q249.2 92.3 248 91.8Q246.9 91.3 246.3 90.2Q245.6 89.2 245.6 87.6Q245.6 85.2 247.5 83.9
            Q249.4 82.6 253.3 82.5L256.1 82.4L256.1 81.4Q256.1 79.3 255.2 78.5Q254.3 77.6 252.7 77.6
            Q251.4 77.6 250.3 78Q249.1 78.4 248.1 78.9L247.4 77Q248.4 76.5 249.8 76.1Q251.3 75.7 252.8 75.7Z
            M256.1 84.1L253.6 84.2Q250.6 84.3 249.4 85.2Q248.1 86 248.1 87.6Q248.1 89 249 89.7
            Q249.8 90.3 251.2 90.3Q253.3 90.3 254.7 89.1Q256.1 87.9 256.1 85.6L256.1 84.1ZM268.7 90.3
            Q269.3 90.3 269.9 90.2Q270.5 90.1 270.9 90L270.9 91.8Q270.5 92 269.7 92.2Q269 92.3 268.3 92.3
            Q267 92.3 265.9 91.9Q264.9 91.4 264.3 90.3Q263.7 89.3 263.7 87.4L263.7 77.8L261.4 77.8L261.4 76.7
            L263.7 75.7L264.6 72.2L266.1 72.2L266.1 75.9L270.8 75.9L270.8 77.8L266.1 77.8L266.1 87.3
            Q266.1 88.8 266.8 89.6Q267.5 90.3 268.7 90.3ZM288 83.9Q288 85.9 287.5 87.5Q287 89 286 90.1
            Q285.1 91.2 283.7 91.7Q282.3 92.3 280.6 92.3Q279 92.3 277.6 91.7Q276.3 91.2 275.3 90.1
            Q274.3 89 273.8 87.5Q273.3 85.9 273.3 83.9Q273.3 81.3 274.2 79.5Q275.1 77.6 276.7 76.6
            Q278.4 75.7 280.7 75.7Q282.9 75.7 284.5 76.6Q286.2 77.6 287.1 79.5Q288 81.3 288 83.9ZM275.8 83.9
            Q275.8 85.9 276.3 87.3Q276.8 88.7 277.9 89.5Q279 90.3 280.6 90.3Q282.3 90.3 283.4 89.5
            Q284.5 88.7 285 87.3Q285.5 85.9 285.5 83.9Q285.5 82 285 80.6Q284.5 79.2 283.4 78.5
            Q282.3 77.7 280.6 77.7Q278.1 77.7 276.9 79.4Q275.8 81 275.8 83.9ZM299.5 75.7Q300 75.7 300.5 75.7
            Q301 75.8 301.5 75.8L301.1 78.1Q300.8 78 300.3 77.9Q299.8 77.9 299.4 77.9Q298.4 77.9 297.5 78.3
            Q296.7 78.7 296 79.4Q295.4 80.1 295 81.1Q294.7 82.1 294.7 83.4L294.7 92L292.2 92L292.2 75.9
            L294.2 75.9L294.5 78.9L294.6 78.9Q295.1 78 295.8 77.3Q296.5 76.5 297.4 76.1Q298.4 75.7 299.5 75.7Z
            """;

    /// Creates the picture.
    SplashPicture() {
        setMinSize(WIDTH, HEIGHT);
        setPrefSize(WIDTH, HEIGHT);
        setMaxSize(WIDTH, HEIGHT);

        getChildren().addAll(new Rectangle(WIDTH, HEIGHT, BACKGROUND),
                outline(NAME, NAME_COLOR), outline(SUBTITLE, SUBTITLE_COLOR), pipeline());
        version().ifPresent(version -> getChildren().add(versionText(version)));
    }

    /// {@return the version of the application, which the build stores in the module descriptor}
    private static Optional<String> version() {
        return Optional.ofNullable(SplashPicture.class.getModule().getDescriptor())
                .flatMap(ModuleDescriptor::rawVersion);
    }

    private static Text versionText(final String version) {
        final var text = new Text(Messages.getString("splash.version").formatted(version));
        text.setFont(Font.font(12));
        text.setFill(VERSION);
        text.setX(WIDTH - MARGIN - text.getLayoutBounds().getWidth());
        text.setY(HEIGHT - MARGIN);
        return text;
    }

    private static Group pipeline() {
        final var pipeline = new Group();
        for (var instruction = 0; instruction < INSTRUCTIONS; instruction++) {
            for (var stage = 0; stage < STAGES.size(); stage++) {
                final var cycle = instruction + stage;
                pipeline.getChildren().add(stage(STAGES.get(stage), PIPELINE_X + cycle * CYCLE_DISTANCE,
                        PIPELINE_Y + instruction * INSTRUCTION_DISTANCE, cycle == HIGHLIGHTED_CYCLE));
            }
        }
        return pipeline;
    }

    private static Group stage(final String name, final double x, final double y, final boolean highlighted) {
        final var box = new Rectangle(x, y, STAGE_WIDTH, STAGE_HEIGHT);
        box.setArcWidth(8);
        box.setArcHeight(8);
        box.setFill(highlighted ? HIGHLIGHT : STAGE);

        final var text = new Text(name);
        text.setFont(Font.font(null, FontWeight.BOLD, 16));
        text.setFill(highlighted ? BACKGROUND : STAGE_TEXT);
        text.setTextOrigin(VPos.CENTER);
        text.setX(x + (STAGE_WIDTH - text.getLayoutBounds().getWidth()) / 2);
        text.setY(y + STAGE_HEIGHT / 2);
        return new Group(box, text);
    }

    private static SVGPath outline(final String content, final Color color) {
        final var path = new SVGPath();
        path.setContent(content);
        path.setFill(color);
        return path;
    }
}
