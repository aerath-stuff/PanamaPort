package com.v7878.unsafe.io;

import static com.v7878.unsafe.Utils.shouldNotHappen;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class Maps {
    private static final CharsetDecoder mapsDecoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE);

    private static final Pattern MAP_ENTRY_REGEX = Pattern.compile(
            "^([0-9a-fA-F]{1,16})-([0-9a-fA-F]{1,16}) +([rwxps-]{4}) +"
                    + "([0-9a-fA-F]{1,16}) +([0-9a-fA-F]{1,8}):([0-9a-fA-F]{1,8}) +"
                    + "([0-9a-fA-F]{1,16})(?: +(.*))?$",
            Pattern.DOTALL);

    public record MMapEntry(long start, long end, String perms,
                            long offset, int dev_major, int dev_minor,
                            long inode, String path) {}

    public static Stream<MMapEntry> maps(String pid) {
        var file = Paths.get((String.format("/proc/%s/maps", pid)));

        try {
            var fis = Files.newInputStream(file);
            var isr = new InputStreamReader(fis, mapsDecoder);
            var br = new BufferedReader(isr);

            return br.lines().onClose(() -> {
                try {
                    br.close();
                } catch (IOException e) {
                    throw shouldNotHappen(e);
                }
            }).map(Maps::parseEntry).filter(Objects::nonNull);
        } catch (IOException e) {
            throw shouldNotHappen(e);
        }
    }

    public static MMapEntry findFirstByPath(String path) {
        var pattern = Pattern.compile(path);
        try (var maps = maps("self")) {
            return maps.filter(entry -> entry.path() != null
                            && pattern.matcher(entry.path()).matches())
                    .findFirst().orElse(null);
        }
    }

    public static MMapEntry findFirst(Predicate<MMapEntry> test) {
        try (var maps = maps("self")) {
            return maps.filter(test).findFirst().orElse(null);
        }
    }

    private static MMapEntry parseEntry(String line) {
        var matcher = MAP_ENTRY_REGEX.matcher(line);
        if (!matcher.matches()) {
            return null;
        }

        String path = matcher.group(8);
        if (path != null) {
            path = path.trim();
            if (path.isEmpty()) {
                path = null;
            }
        }

        // noinspection DataFlowIssue
        return new MMapEntry(
                Long.parseUnsignedLong(matcher.group(1), 16),
                Long.parseUnsignedLong(matcher.group(2), 16),
                matcher.group(3),
                Long.parseUnsignedLong(matcher.group(4), 16),
                Integer.parseUnsignedInt(matcher.group(5), 16),
                Integer.parseUnsignedInt(matcher.group(6), 16),
                Long.parseUnsignedLong(matcher.group(7), 16),
                path);
    }
}
