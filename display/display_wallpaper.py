#!/usr/bin/env python3
"""全屏显示指定图片（cover 铺满，无边框，始终置顶）。"""
import gi

gi.require_version("Gtk", "3.0")
gi.require_version("GdkPixbuf", "2.0")
from gi.repository import Gtk, GdkPixbuf, Gdk

IMAGE_PATH = "/home/a30317/picture.jpg"


class WallpaperWindow(Gtk.Window):
    def __init__(self, pixbuf):
        super().__init__(type=Gtk.WindowType.TOPLEVEL)
        self.pixbuf = pixbuf
        self._cache = None  # (w, h, scaled_pixbuf)

        self.set_title("wallpaper")
        self.set_decorated(False)
        self.set_resizable(False)
        self.set_keep_above(True)

        self.da = Gtk.DrawingArea()
        self.da.connect("draw", self._on_draw)
        self.add(self.da)

        self.connect("key-press-event", self._on_key)
        self.connect("destroy", Gtk.main_quit)

        self.fullscreen()

    def _scaled(self, w, h):
        if self._cache and self._cache[0] == w and self._cache[1] == h:
            return self._cache[2]
        pw = self.pixbuf.get_width()
        ph = self.pixbuf.get_height()
        if pw <= 0 or ph <= 0:
            return None
        scale = max(w / pw, h / ph)
        dw = max(1, int(pw * scale + 0.5))
        dh = max(1, int(ph * scale + 0.5))
        scaled = self.pixbuf.scale_simple(dw, dh, GdkPixbuf.InterpType.BILINEAR)
        self._cache = (w, h, scaled)
        return scaled

    def _on_draw(self, widget, cr):
        alloc = widget.get_allocation()
        w, h = alloc.width, alloc.height
        if w <= 0 or h <= 0:
            return False
        scaled = self._scaled(w, h)
        if scaled is None:
            return False
        dx = (w - scaled.get_width()) / 2.0
        dy = (h - scaled.get_height()) / 2.0
        Gdk.cairo_set_source_pixbuf(cr, scaled, dx, dy)
        cr.paint()
        return False

    def _on_key(self, widget, event):
        if event.keyval in (Gdk.KEY_Escape, Gdk.KEY_q, Gdk.KEY_Q):
            Gtk.main_quit()
        return False


def main():
    pixbuf = GdkPixbuf.Pixbuf.new_from_file(IMAGE_PATH)
    win = WallpaperWindow(pixbuf)
    win.show_all()
    Gtk.main()


if __name__ == "__main__":
    main()
