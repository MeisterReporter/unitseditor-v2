# LayerRenderer - 2D Image Layer Renderer for JavaFX

A high-performance 2D rendering system for compositing and animating multiple image layers in JavaFX applications.

## Features

- **Multi-layer rendering** with transparency support
- **60 FPS frame rate limiting** for consistent performance
- **Image tiling/looping** for seamless backgrounds
- **Flexible animation system** with time-based and delta-based modes
- **Multiple loop modes**: ONCE, LOOP, BOUNCE
- **Transform properties**: Position, Rotation, Scale, Alpha
- **Efficient canvas-based rendering**
- **Low memory footprint** with reusable layer instances

## Architecture

### Core Classes

- **LayerRenderer**: Main rendering engine with 60 FPS animation loop
- **RenderLayer**: Individual layer with image and transformation state
- **LayerTransform**: Mutable transformation properties (x, y, rotation, scale, alpha)
- **LayerAnimation**: Property animation with time or delta-based progression
- **LayerAnimationBuilder**: Fluent API for creating animations

## Quick Start

### Basic Setup

```java
// Create renderer with canvas dimensions
LayerRenderer renderer = new LayerRenderer(800, 600);

// Create a layer with an image
Image myImage = new Image("file:image.png");
RenderLayer layer = new RenderLayer(myImage, 100, 100, 0, 1, 1);

// Add layer and start rendering
renderer.addLayer(layer);
renderer.start();

// Display in your UI
imageView.setImage(renderer.getCanvas().snapshot(null, null));
```

### Creating Animations

#### Time-based Animation

```java
// Animate X position over 2 seconds
LayerAnimation moveAnimation = LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0)
    .to(200)
    .duration(Duration.seconds(2))
    .build();

layer.addAnimation(moveAnimation);
```

#### Delta-based Animation

```java
// Add 2 pixels per frame to X position
LayerAnimation scrollAnimation = LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0)
    .to(800)
    .delta(2.0)
    .loop()
    .build();

layer.addAnimation(scrollAnimation);
```

#### Multiple Simultaneous Animations

```java
// Rotate while moving
LayerAnimation rotation = LayerAnimationBuilder
    .animate(LayerAnimation.Property.ROTATION)
    .from(0)
    .to(360)
    .duration(Duration.seconds(3))
    .loop()
    .build();

LayerAnimation movement = LayerAnimationBuilder
    .animate(LayerAnimation.Property.Y)
    .from(100)
    .to(500)
    .duration(Duration.seconds(5))
    .bounce()
    .build();

layer.addAnimation(rotation);
layer.addAnimation(movement);
```

### Tiling/Looping Layers

Perfect for scrolling backgrounds:

```java
RenderLayer backgroundLayer = new RenderLayer(bgImage, 0, 0, 0, 1, 1);
backgroundLayer.setLooping(true);

// Create infinite horizontal scroll
LayerAnimation scroll = LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0)
    .to(-bgImage.getWidth())
    .duration(Duration.seconds(10))
    .loop()
    .build();

backgroundLayer.addAnimation(scroll);
```

## Animation Properties

| Property | Description | Range |
|----------|-------------|-------|
| `X` | Horizontal position | Any double |
| `Y` | Vertical position | Any double |
| `ROTATION` | Rotation in degrees | Any double |
| `SCALE_X` | Horizontal scale factor | Any double |
| `SCALE_Y` | Vertical scale factor | Any double |
| `ALPHA` | Opacity | 0.0 - 1.0 |

## Loop Modes

- **ONCE**: Plays animation once and stops
- **LOOP**: Restarts from beginning when reaching end
- **BOUNCE**: Reverses direction at both ends (ping-pong)

## Performance Considerations

### Optimizations Implemented

- Canvas-based rendering (GPU accelerated)
- Frame rate limiting to 60 FPS
- Efficient tiling algorithm (only renders visible tiles)
- Animation culling (invisible layers are not updated)
- Reusable transform objects (no garbage creation per frame)

### Best Practices

1. **Reuse layers** instead of creating new ones each frame
2. **Use looping** for repeating backgrounds instead of large images
3. **Limit layer count** - typically 5-10 layers is optimal
4. **Preload images** before adding to layers
5. **Remove completed animations** to reduce iteration overhead
6. **Set layers invisible** when not needed instead of removing them

### Memory Usage

Approximate memory per layer:
- Layer object: ~200 bytes
- Transform: ~64 bytes
- Animation: ~128 bytes each
- Image: Depends on resolution (not duplicated per layer)

## Advanced Usage

### Custom Animation Control

```java
LayerAnimation anim = new LayerAnimation(
    LayerAnimation.Property.X,
    0, 100,
    Duration.seconds(2),
    LayerAnimation.LoopMode.ONCE
);

anim.start();    // Start animation
anim.pause();    // Pause without resetting
anim.resume();   // Continue from paused position
anim.stop();     // Stop and reset
```

### Dynamic Layer Manipulation

```java
// Change image at runtime
layer.setImage(newImage);

// Toggle visibility
layer.setVisible(false);

// Direct transform manipulation
layer.getTransform().setPosition(100, 200);
layer.getTransform().setRotation(45);
layer.getTransform().setAlpha(0.5);

// Clear all animations
layer.clearAnimations();
```

### Parallax Scrolling Example

```java
// Background layer - slow
RenderLayer bg = new RenderLayer(bgImage, 0, 0, 0, 1, 1);
bg.setLooping(true);
bg.addAnimation(LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0).to(-bgImage.getWidth())
    .duration(Duration.seconds(20))
    .loop().build());

// Midground layer - medium speed
RenderLayer mg = new RenderLayer(mgImage, 0, 0, 0, 1, 1);
mg.setLooping(true);
mg.addAnimation(LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0).to(-mgImage.getWidth())
    .duration(Duration.seconds(10))
    .loop().build());

// Foreground layer - fast
RenderLayer fg = new RenderLayer(fgImage, 0, 0, 0, 1, 1);
fg.setLooping(true);
fg.addAnimation(LayerAnimationBuilder
    .animate(LayerAnimation.Property.X)
    .from(0).to(-fgImage.getWidth())
    .duration(Duration.seconds(5))
    .loop().build());

renderer.addLayer(bg);
renderer.addLayer(mg);
renderer.addLayer(fg);
```

## Integration with JavaFX

### Using with ImageView

```java
ImageView view = new ImageView();
AnimationTimer updater = new AnimationTimer() {
    @Override
    public void handle(long now) {
        view.setImage(renderer.snapshot());
    }
};
updater.start();
```

### Direct Canvas Display

```java
// Preferred method - no copying overhead
StackPane root = new StackPane(renderer.getCanvas());
Scene scene = new Scene(root, 800, 600);
```

## License

This renderer is part of the RAWEdit Units Editor project.
