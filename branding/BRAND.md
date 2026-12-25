# Kadr AI · Кадр AI

Write **Kadr AI** in English and **Кадр AI** in Russian. Keep the two letters AI in Latin script. The website opens with “From screenshot to solution.” and «От снимка до решения.». Use an actual question and a concrete step when demonstrating the product.

## Mark

The four corners describe the selected screen area. The central dot indicates focus. Use the [full SVG](logo/kadr.svg) for the website and [simplified SVG](icons/micro.svg) at 16–32 pixels. Preserve a clear area of one eighth of the mark width around it. Do not stretch, rotate, add effects or remove the teal ground. For single-color printing, use the frame and dot as knockouts on a solid field. The [existing Android launcher](../app/src/main/res/drawable/mark.xml) retains its star variant for continuity.

The repository uses [the raster mark](../docs/images/icon.png). The [social preview](social.png) is a 1280 × 640 PNG for GitHub. It depicts the website’s probability example with a prepared answer.

## Visual language

The [web palette](palette.json) follows the [Windows theme](../windows/standalone/UI.java). Paper white is reserved for the exercise and light-mode surfaces. The dark answer panel distinguishes model output from the question. Use the success color with an explanation or icon, and the error color with text. Focus remains visible on either theme. Use mint only on dark backgrounds.

The website uses the local Latin and Cyrillic subsets of Manrope with Segoe UI and sans-serif fallbacks. Mathematical text uses Georgia or serif. The app retains native fonts. Original assets are GPL-3.0-only. Manrope uses the [SIL Open Font License](../website/Manrope-OFL.txt).

## Screenshots

Use synthetic data. The desktop example comes from the [offline renderer](../windows/standalone/tests/Demo.java). Keep a static version beside each GIF and identify prepared responses. The Android example demonstrates Quick start. Regenerate media after visible interface changes, then update the corresponding SHA-256 entries.
