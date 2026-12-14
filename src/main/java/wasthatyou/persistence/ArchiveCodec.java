package wasthatyou.persistence;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import wasthatyou.mind.domain.Cell;
import wasthatyou.mind.domain.Context.Identity;
import wasthatyou.mind.knowledge.Episode;
import wasthatyou.mind.knowledge.EpisodicMemory;
import wasthatyou.mind.perception.Ambience;
import wasthatyou.mind.knowledge.RegionalMemory;
import wasthatyou.mind.knowledge.RegionalMemory.Fact;
import wasthatyou.mind.knowledge.RegionalMemory.Region;
import wasthatyou.mind.knowledge.RegionalMemory.Snapshot;
import wasthatyou.mind.knowledge.RegionalMemory.State;
import wasthatyou.mind.knowledge.RegionalMemory.Totals;

/** Restricted uncompressed NBT. The only payload is data.snapshot (TAG_Byte_Array).
 * Reading the fixed prefix before any variable length avoids unbounded NBT allocations or nesting. */
final class ArchiveCodec {
    static final int MAX_BYTES = 1 << 20;
    static final String FIELD = "snapshot";
    static final int MAJOR = 1, MINOR = 1;
    private static final int DIGEST = 32;

    static final class UnsupportedFormat extends IOException {
        private static final long serialVersionUID = 1;
    }

    private ArchiveCodec() {}

    private static byte[] hash(byte[] data, int length) {
        try {
            var sha = MessageDigest.getInstance("SHA-256");
            sha.update(data, 0, length);
            return sha.digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static byte[] payload(Snapshot image) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(MAJOR);
            out.writeInt(MINOR);
            out.writeInt(RegionalMemory.POLICY);
            out.writeLong(image.identity().save().getMostSignificantBits());
            out.writeLong(image.identity().save().getLeastSignificantBits());
            out.writeLong(image.tick());
            var totals = image.totals();
            out.writeLong(totals.promoted());
            out.writeLong(totals.reinforced());
            out.writeLong(totals.disputed());
            out.writeLong(totals.withdrawn());
            out.writeLong(totals.expired());
            out.writeLong(totals.evicted());
            out.writeInt(image.records().size());
            for (var fact : image.records()) {
                // Dimension keys are restricted to ASCII by Region. At most 158 bytes per row.
                out.writeByte(fact.region().dimension().length());
                out.writeBytes(fact.region().dimension());
                var cell = fact.region().cell();
                out.writeInt(cell.x());
                out.writeInt(cell.y());
                out.writeInt(cell.z());
                out.writeLong(fact.first());
                out.writeLong(fact.last());
                out.writeByte(switch (fact.state()) {
                    case CORROBORATED -> 1;
                    case DISPUTED -> 2;
                    case WITHDRAWN -> 3;
                });
            }
            out.writeInt(image.episodes().size());
            for (var episode : image.episodes()) {
                writeKey(out, episode.dimension());
                out.writeInt(episode.region().x());
                out.writeInt(episode.region().y());
                out.writeInt(episode.region().z());
                out.writeLong(episode.premise());
                out.writeLong(episode.opened());
                out.writeLong(episode.closed());
                // Stable closed vocabulary, never ordinal values or user-supplied text.
                writeKey(out, episode.ambience().cycle().name());
                writeKey(out, episode.ambience().sky().name());
                writeKey(out, episode.strategy().name());
                writeKey(out, episode.expected().name());
                writeKey(out, episode.observed().name());
                writeKey(out, episode.confidence().name());
            }
            out.write(hash(bytes.toByteArray(), bytes.size()));
        }
        return bytes.toByteArray();
    }

    private static void writeKey(DataOutputStream out, String value) throws IOException {
        if (value.length() > 128) throw new IOException("Oversized key");
        out.writeByte(value.length());
        out.writeBytes(value);
    }

    private static String readKey(ByteBuffer data) throws IOException {
        int length = Byte.toUnsignedInt(data.get());
        if (length > 128 || length > data.remaining()) throw new IOException("Invalid key width");
        var value = new String(data.array(), data.position(), length, StandardCharsets.US_ASCII);
        data.position(data.position() + length);
        return value;
    }

    private static byte[] prefix() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(10);
            out.writeUTF("data");
            out.writeByte(7);
            out.writeUTF(FIELD);
        }
        return bytes.toByteArray();
    }

    static byte[] encode(Snapshot image) throws IOException {
        var header = prefix();
        var body = payload(image);
        int length = header.length + 4 + body.length + 2;
        if (length > MAX_BYTES) throw new IOException("Archive too large");
        return ByteBuffer.allocate(length).put(header).putInt(body.length).put(body).putShort((short) 0).array();
    }

    static Snapshot decode(byte[] file) throws IOException {
        try {
            var header = prefix();
            if (file.length > MAX_BYTES || file.length < header.length + 6 + DIGEST
                    || !Arrays.equals(file, 0, header.length, header, 0, header.length))
                throw new IOException("Invalid NBT envelope");
            var input = ByteBuffer.wrap(file);
            input.position(header.length);
            if (input.getInt() != input.remaining() - 2 || input.getShort(file.length - 2) != 0)
                throw new IOException("Invalid length");
            var body = Arrays.copyOfRange(file, input.position(), file.length - 2);
            int size = body.length - DIGEST;
            if (!MessageDigest.isEqual(hash(body, size), Arrays.copyOfRange(body, size, body.length)))
                throw new IOException("Integrity check failed");
            var data = ByteBuffer.wrap(body, 0, size);
            int major = data.getInt(), minor = data.getInt();
            if (major != MAJOR || minor < 0 || minor > MINOR || data.getInt() != RegionalMemory.POLICY)
                throw new UnsupportedFormat();
            var id = new UUID(data.getLong(), data.getLong());
            if (id.equals(new UUID(0, 0))) throw new IOException("Empty identity");
            var identity = new Identity(id);
            long tick = data.getLong();
            var totals = new Totals(data.getLong(), data.getLong(), data.getLong(),
                data.getLong(), data.getLong(), data.getLong());
            int count = data.getInt();
            if (count < 0 || count > RegionalMemory.CAPACITY) throw new IOException("Record limit");
            var facts = new ArrayList<Fact>(count);
            for (int i = 0; i < count; i++) {
                int length = Byte.toUnsignedInt(data.get());
                if (length > 128 || length > data.remaining()) throw new IOException("Dimension limit");
                var dimension = new String(body, data.position(), length, StandardCharsets.US_ASCII);
                data.position(data.position() + length);
                var cell = new Cell(data.getInt(), data.getInt(), data.getInt());
                var region = new Region(dimension, cell);
                long first = data.getLong(), last = data.getLong();
                State state = switch (data.get()) {
                    case 1 -> State.CORROBORATED;
                    case 2 -> State.DISPUTED;
                    case 3 -> State.WITHDRAWN;
                    default -> throw new IOException("Invalid state");
                };
                facts.add(new Fact(region, first, last, state));
            }
            int length = minor == 0 ? 0 : data.getInt();
            if (length < 0 || length > EpisodicMemory.CAPACITY) throw new IOException("Episode limit");
            var episodes = new ArrayList<Episode>(length);
            for (int i = 0; i < length; i++) {
                var dimension = readKey(data);
                var region = new Cell(data.getInt(), data.getInt(), data.getInt());
                long premise = data.getLong(), opened = data.getLong(), closed = data.getLong();
                var ambient = new Ambience(Ambience.Cycle.valueOf(readKey(data)), Ambience.Sky.valueOf(readKey(data)));
                episodes.add(new Episode(dimension, region, ambient, premise, opened, closed,
                    Episode.Strategy.valueOf(readKey(data)), Episode.Forecast.valueOf(readKey(data)),
                    Episode.Observation.valueOf(readKey(data)), Episode.Confidence.valueOf(readKey(data))));
            }
            if (data.hasRemaining()) throw new IOException("Unexpected data");
            return new Snapshot(identity, tick, totals, facts, episodes);
        } catch (IllegalArgumentException | java.nio.BufferUnderflowException malformed) {
            throw new IOException("Invalid archive", malformed);
        }
    }
}
