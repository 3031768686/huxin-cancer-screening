#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""全屏显示一张图片（电子相框/壁纸模式）。

按 Esc 或点击窗口可退出。
"""
import gi

gi.require_version("Gtk", "3.0")
gi.require_version("Gdk", "3.0")
from gi.repository import Gtk, Gdk, GdkPixbuf

IMAGE = "/home/a30317/picture.jpg"


def load_cover(pixbuf, screen_w, screen_h):
    """按 cover 方式缩放：保持比例、填满屏幕，多余部分交给全屏窗口裁剪。"""
    iw = pixbuf.get_width()
    ih = pixbuf.get_height()
    if iw <= 0 or ih <= 0 or screen_w <= 0 or screen_h <= 0:
        return pixbuf
    scale = max(screen_w / iw, screen_h / ih)
    nw = max(1, int(iw * scale + 0.5))
    nh = max(1, int(ih * scale + 0.5))
    return pixbuf.scale_simple(nw, nh, GdkPixbuf.InterpType.BILINEAR)


def main():
    win = Gtk.Window()
    display = Gdk.Display.get_default()
    monitor = display.get_primary_monitor() or display.get_monitor(0)
    geo = monitor.get_geometry()
    pixbuf = GdkPixbuf.Pixbuf.new_from_file(IMAGE)
    pixbuf = load_cover(pixbuf, geo.width, geo.height)

    img = Gtk.Image.new_from_pixbuf(pixbuf)
    img.set_halign(Gtk.Align.CENTER)
    img.set_valign(Gtk.Align.CENTER)

    win.add(img)
    win.set_decorated(False)
    win.set_keep_above(True)
    win.fullscreen()
    win.connect("destroy", Gtk.main_quit)
    win.connect("key-press-event", lambda w, e: Gtk.main_quit())
    win.show_all()
    Gtk.main()


if __name__ == "__main__":
    main()
