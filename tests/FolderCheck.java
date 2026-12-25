// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.io.File;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;

class FolderCheck {
    public static void main(String[] args) throws Exception {
        Path primary = Files.createTempDirectory(Paths.get("work"), "folder-case");
        Path card = Files.createTempDirectory(Paths.get("work"), "folder-sd");
        ScreenshotFolders empty = new ScreenshotFolders();
        empty.scan(primary.toFile(), "primary");
        assert empty.best() == null;
        Path first = Files.createDirectories(primary.resolve("Pictures/Screenshots"));
        Path second = Files.createDirectories(primary.resolve("DCIM/Screenshots"));
        Files.setLastModifiedTime(first, FileTime.fromMillis(100000));
        Files.setLastModifiedTime(second, FileTime.fromMillis(200000));
        ScreenshotFolders both = new ScreenshotFolders();
        both.scan(primary.toFile(), "primary");
        assert both.best().equals("primary:DCIM/Screenshots");
        assert both.paths.size()==2;
        Files.setLastModifiedTime(first, FileTime.fromMillis(300000));
        ScreenshotFolders updated = new ScreenshotFolders();
        updated.scan(primary.toFile(), "primary");
        assert updated.best().equals("primary:Pictures/Screenshots");
        Path third = Files.createDirectories(card.resolve("Снимки экрана").resolveSibling("Pictures/Снимки экрана"));
        updated.scan(card.toFile(), "ABCD");
        assert updated.best().equals("ABCD:Pictures/Снимки экрана");
        assert ScreenshotFolders.display("primary:DCIM/Screenshots").equals("DCIM/Screenshots");
        assert ScreenshotFolders.display(updated.best()).equals(updated.best());
        System.out.println("PASS empty, multiple directories, recency, removable volume, localization and display");
        for(Path dir: new Path[]{first,second,third}) {
            Files.delete(dir);
            Files.delete(dir.getParent());
        }
        Files.delete(primary);
        Files.delete(card);
    }
}
