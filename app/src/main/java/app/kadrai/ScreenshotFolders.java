// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

final class ScreenshotFolders {
    private static final String[] PATHS = {
        "Pictures/Screenshots", "DCIM/Screenshots", "Screenshots",
        "Pictures/Screenshot", "DCIM/Screenshot", "Pictures/Screen captures",
        "DCIM/Screen captures", "Pictures/Скриншоты", "DCIM/Скриншоты",
        "Pictures/Снимки экрана", "DCIM/Снимки экрана"
    };

    final List<String> paths = new ArrayList<>();
    private final List<Long> modified = new ArrayList<>();

    void scan(File root, String volume) {
        if (root == null || volume == null) return;
        for (String path : PATHS) {
            File directory = new File(root, path);
            if (!directory.isDirectory()) continue;
            // Directory metadata is available even when Android hides individual photos.
            long time = directory.lastModified();
            int index = 0;
            while (index < modified.size() && modified.get(index) >= time) index++;
            paths.add(index, volume + ":" + path);
            modified.add(index, time);
        }
    }

    String best() {
        return paths.isEmpty() ? null : paths.get(0);
    }

    static String display(String id) {
        return id.startsWith("primary:") ? id.substring(8) : id;
    }
}
