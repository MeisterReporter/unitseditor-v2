package org.rawedit.unitseditor.agent;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.audio.AudioFile;
import org.rawedit.unitseditor.petroglyph.files.bink.BinkFile;
import org.rawedit.unitseditor.petroglyph.files.dat.DATFileParser;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.tec.TecFile;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Says in words what a binary file contains, for models that cannot look at it.
 */
final class FileSummary {

    private FileSummary() {
    }

    static String of(File file) throws IOException {
        String type = FilenameUtils.getExtension(file.getName()).toLowerCase(Locale.ROOT);
        String content = switch (type) {
            case "alo" -> {
                byte[] bytes = Files.readAllBytes(file.toPath());
                yield AlamoParser.isParticleFile(bytes) ? particle(new AlamoParser().parseParticle(bytes))
                        : model(new AlamoParser().parseModel(bytes));
            }
            case "ala" -> animation(AlamoAnimationParser.parse(Files.readAllBytes(file.toPath())));
            case "dds", "tga" -> {
                TextureFile texture = TextureFile.read(Files.readAllBytes(file.toPath()));
                yield "Texture, %d x %d pixels, format %s, %d mip levels".formatted(texture.width(), texture.height(),
                        texture.formatName(), texture.mipCount());
            }
            case "wav", "mp3" -> {
                AudioFile audio = AudioFile.read(Files.readAllBytes(file.toPath()));
                yield "Sound, %s, %.2f seconds, %d Hz, %d channels%s".formatted(audio.codec(), audio.audio().duration(),
                        audio.audio().sampleRate(), audio.audio().channelCount(),
                        audio.readyForGame() ? "" : ". The game may not play this format");
            }
            case "bik" -> {
                BinkFile movie = BinkFile.parse(Files.readAllBytes(file.toPath()));
                yield "Movie, %d x %d pixels, %.1f seconds, %.2f frames per second, %d sound tracks".formatted(
                        movie.width(), movie.height(), movie.duration(), movie.framesPerSecond(), movie.audioTracks().size());
            }
            case "tec" -> {
                TecFile path = TecFile.read(Files.readAllBytes(file.toPath()));
                StringBuilder b = new StringBuilder("Camera path, duration " + path.duration());
                for (TecFile.Track track : TecFile.Track.values()) {
                    b.append("\n").append(track.name().toLowerCase(Locale.ROOT)).append(": ")
                            .append(path.keys(track).size()).append(" keys");
                }
                yield b.toString();
            }
            case "dat" -> {
                DATFile texts = DATFileParser.parseFile(file);
                yield "Texts, %d entries. Use get_text and set_text for them".formatted(texts.getTextItemCount());
            }
            case "mtd" -> {
                MTDFile icons = MTDFile.read(Files.readAllBytes(file.toPath()));
                yield "Directory of %d icons: %s".formatted(icons.getRecords().size(), String.join(", ", icons.getKeys()));
            }
            case "meg" -> "Archive of %d files".formatted(MegArchive.open(file).entries().size());
            default -> "The content of this type is unknown";
        };
        return "%s (%,d bytes)\n%s".formatted(file.getName(), file.length(), content);
    }

    private static String model(AlamoObjectFile model) {
        StringBuilder b = new StringBuilder("Model, %d vertices, %d triangles\nBones (%d): ".formatted(
                model.getVertexCount(), model.getTriangleCount(), model.getBones().size()));
        b.append(model.getBones().stream().map(Bone::getName).collect(Collectors.joining(", ")));
        for (MeshChunk mesh : model.getMeshChunks()) {
            b.append("\nMesh ").append(mesh.getName());
            Bone bone = model.getBone(mesh.getConstraintBoneIndex());
            if (bone != null) b.append(" on bone ").append(bone.getName());
            if (!mesh.isVisible()) b.append(", hidden");
            if (mesh.hasCollision()) b.append(", collision");
            for (SubMeshChunk part : mesh.getMeshes()) {
                if (part.getMaterialInfo() != null) b.append("; shader ").append(part.getMaterialInfo().getShaderName()).append(": ").append(part.getMaterialInfo().getParameters());
            }
        }
        List<ProxyChunk> proxies = model.getProxies();
        if (!proxies.isEmpty()) {
            b.append("\nAttached particles and lights: ").append(proxies.stream().map(p -> {
                Bone bone = model.getBone(p.getBoneIndex());
                return p.getName() + (bone == null ? "" : " on " + bone.getName());
            }).collect(Collectors.joining(", ")));
        }
        return b.toString();
    }

    private static String particle(ParticleFile particle) {
        StringBuilder b = new StringBuilder("Particle system %s, %d emitters".formatted(particle.getName(),
                particle.getEmitterCount()));
        for (ParticleEmitter emitter : particle.getEmitters()) {
            b.append("\nEmitter ").append(emitter.getName()).append(", texture ").append(emitter.getColorTexture());
        }
        return b.toString();
    }

    private static String animation(AlamoAnimation animation) {
        return "Animation, %d frames at %.0f per second (%.2f seconds)\nMoved bones: %s".formatted(
                animation.getFrameCount(), animation.getFramesPerSecond(), animation.getDuration(),
                animation.getTracks().stream().filter(AnimationTrack::isAnimated).map(AnimationTrack::getBoneName)
                        .collect(Collectors.joining(", ")));
    }
}
