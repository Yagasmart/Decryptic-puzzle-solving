# Draws the app's two opening images into res/drawable-nodpi (Windows PowerShell, no other tools needed):
#   launch_logo.png   the still logo, shown while the app loads (transparent background)
#   launch_intro.gif  the same logo, in which "aba" (father) and "ima" (mother) are written into the grid letter
#                     by letter: aba across from right to left, then ima down from the same first letter. The
#                     word being written is highlighted; ima's column lights up just before its letters come
# The GIF's first frame looks exactly like the still logo on navy, so one takes over from the other unnoticed.
# Usage: powershell -ExecutionPolicy Bypass -File tools\draw-launch-images.ps1 [-Out <folder>]
param([string]$Out = (Join-Path $PSScriptRoot '..\app\src\main\res\drawable-nodpi'))

Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Drawing.Text;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;

public static class LaunchImages
{
    const int W = 1200, H = 380, Cell = 86, Left = 82, Top = (H - 4 * Cell) / 2;
    static readonly Color Navy = Color.FromArgb(0x1F, 0x2A, 0x44);
    static readonly Color Yellow = Color.FromArgb(0xFF, 0xC8, 0x57);
    static readonly Color FrameColor = Color.FromArgb(0xE6, 0xE9, 0xF0);

    // Row, column. The top row and the right column are open after the first cell: the two words cross there.
    static readonly int[][] Blocks = { new[] { 0, 0 }, new[] { 1, 2 }, new[] { 2, 0 }, new[] { 3, 2 } };

    class Letter { public char C; public int Row, Col; }

    // Alef bet alef, across from the top right corner; then yod mem alef, down from the same alef.
    static readonly Letter[] Across = {
        new Letter { C = '\u05D0', Row = 0, Col = 3 }, new Letter { C = '\u05D1', Row = 0, Col = 2 }, new Letter { C = '\u05D0', Row = 0, Col = 1 } };
    static readonly Letter[] Down = {
        new Letter { C = '\u05D9', Row = 1, Col = 3 }, new Letter { C = '\u05DE', Row = 2, Col = 3 }, new Letter { C = '\u05D0', Row = 3, Col = 3 } };

    const int WipeFrames = 6, WipeMs = 40, LetterGapMs = 80, FirstHoldMs = 250, WordGapMs = 200, TurnHoldMs = 400, LastHoldMs = 700;

    class Shot { public int[] Pixels; public int Ms; }

    public static string Draw(string folder)
    {
        using (var still = Render(Color.Transparent, false, new List<Letter>(), null, 0))
            still.Save(Path.Combine(folder, "launch_logo.png"), ImageFormat.Png);

        var shots = new List<Shot>();
        var written = new List<Letter>();
        Add(shots, false, written, null, 0, FirstHoldMs);
        Write(shots, false, written, Across);
        shots[shots.Count - 1].Ms += WordGapMs;
        // The highlight turns to the second word a moment before its letters are written.
        Add(shots, true, written, null, 0, TurnHoldMs);
        Write(shots, true, written, Down);
        shots[shots.Count - 1].Ms += LastHoldMs;

        string gif = Path.Combine(folder, "launch_intro.gif");
        int colors = Gif.Save(gif, W, H, shots.Select(s => s.Pixels).ToList(), shots.Select(s => s.Ms).ToList(), Navy.ToArgb());
        return string.Format("{0} frames, {1} ms, {2} colours, {3} KB", shots.Count, shots.Sum(s => s.Ms), colors, new FileInfo(gif).Length / 1024);
    }

    // Each letter is uncovered from right to left, the way it's written.
    static void Write(List<Shot> shots, bool down, List<Letter> written, Letter[] word)
    {
        foreach (var l in word)
        {
            for (int f = 1; f <= WipeFrames; f++) Add(shots, down, written, l, f / (float)WipeFrames, WipeMs);
            shots[shots.Count - 1].Ms += LetterGapMs;
            written.Add(l);
        }
    }

    static void Add(List<Shot> shots, bool down, List<Letter> written, Letter writing, float progress, int ms)
    {
        using (var b = Render(Navy, down, written, writing, progress))
        {
            var px = new int[W * H];
            var d = b.LockBits(new Rectangle(0, 0, W, H), ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
            Marshal.Copy(d.Scan0, px, 0, px.Length);
            b.UnlockBits(d);
            shots.Add(new Shot { Pixels = px, Ms = ms });
        }
    }

    // The logo on a background. The entry being written is yellow: the top row, or (down) the right column.
    static Bitmap Render(Color background, bool down, List<Letter> written, Letter writing, float progress)
    {
        var bmp = new Bitmap(W, H, PixelFormat.Format32bppArgb);
        using (var g = Graphics.FromImage(bmp))
        {
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAliasGridFit;
            g.Clear(background);
            for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++)
            {
                bool block = Blocks.Any(b => b[0] == r && b[1] == c);
                bool entry = down ? c == 3 : r == 0;
                using (var brush = new SolidBrush(block ? Navy : entry ? Yellow : Color.White))
                    g.FillRectangle(brush, Left + c * Cell, Top + r * Cell, Cell, Cell);
            }
            foreach (var l in written) DrawLetter(g, l, 1);
            if (writing != null) DrawLetter(g, writing, progress);
            using (var pen = new Pen(Navy, 5)) for (int k = 0; k <= 4; k++)
            {
                g.DrawLine(pen, Left + k * Cell, Top, Left + k * Cell, Top + 4 * Cell);
                g.DrawLine(pen, Left, Top + k * Cell, Left + 4 * Cell, Top + k * Cell);
            }
            using (var frame = new Pen(FrameColor, 4)) g.DrawRectangle(frame, Left, Top, 4 * Cell, 4 * Cell);

            // The name, and the Hebrew tagline under it, right-aligned to the name.
            using (var nameFont = new Font("Arial", 132, FontStyle.Bold, GraphicsUnit.Pixel))
            using (var tagFont = new Font("Arial", 70, FontStyle.Bold, GraphicsUnit.Pixel))
            using (var white = new SolidBrush(Color.White))
            using (var yellow = new SolidBrush(Yellow))
            using (var rtl = new StringFormat(StringFormatFlags.DirectionRightToLeft))
            {
                float x = Left + 4 * Cell + 56;
                var size = g.MeasureString("Decryptic", nameFont);
                float y = Top + (4 * Cell - (size.Height + 6 + g.MeasureString("X", tagFont).Height)) / 2;
                g.DrawString("Decryptic", nameFont, white, x, y);
                g.DrawString("\u05EA\u05E9\u05D1\u05E6\u05D9 \u05D4\u05D9\u05D2\u05D9\u05D5\u05DF", tagFont, yellow,
                    new RectangleF(x, y + size.Height + 6, size.Width - 10, 100), rtl);
            }
        }
        return bmp;
    }

    // Letters are centred across their cell and share a baseline (a yod stays up high, as in print).
    static void DrawLetter(Graphics g, Letter l, float progress)
    {
        using (var family = new FontFamily("Arial"))
        using (var path = new GraphicsPath())
        using (var alef = new GraphicsPath())
        using (var brush = new SolidBrush(Navy))
        {
            path.AddString(l.C.ToString(), family, (int)FontStyle.Bold, 98, PointF.Empty, StringFormat.GenericTypographic);
            alef.AddString("\u05D0", family, (int)FontStyle.Bold, 98, PointF.Empty, StringFormat.GenericTypographic);
            RectangleF box = path.GetBounds(), a = alef.GetBounds();
            float x = Left + (l.Col + 0.5f) * Cell - (box.Left + box.Width / 2);
            float y = Top + (l.Row + 0.5f) * Cell - (a.Top + a.Height / 2);
            using (var move = new Matrix(1, 0, 0, 1, x, y)) path.Transform(move);
            float shown = (box.Width + 4) * progress;
            var state = g.Save();
            g.SetClip(new RectangleF(x + box.Right + 2 - shown, Top + l.Row * Cell, shown, Cell));
            g.FillPath(brush, path);
            g.Restore(state);
        }
    }
}

// A small animated GIF writer: one palette for all frames, each frame only the rectangle that changed. Without a
// loop block, it plays once.
static class Gif
{
    public static int Save(string file, int w, int h, List<int[]> frames, List<int> ms, int keep)
    {
        int[] palette = Palette(frames, keep);
        var cache = new Dictionary<int, byte>();
        using (var o = new BinaryWriter(File.Create(file)))
        {
            o.Write(System.Text.Encoding.ASCII.GetBytes("GIF89a"));
            o.Write((ushort)w); o.Write((ushort)h);
            o.Write((byte)0xF7); o.Write((byte)0); o.Write((byte)0); // 256 global colours
            for (int i = 0; i < 256; i++)
            {
                int c = i < palette.Length ? palette[i] : 0;
                o.Write((byte)(c >> 16)); o.Write((byte)(c >> 8)); o.Write((byte)c);
            }
            int[] before = null;
            for (int f = 0; f < frames.Count; f++)
            {
                int[] px = frames[f];
                int x0 = 0, y0 = 0, x1 = w - 1, y1 = h - 1;
                if (before != null)
                {
                    x0 = w; y0 = h; x1 = -1; y1 = -1;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
                        if (px[y * w + x] != before[y * w + x])
                        { x0 = Math.Min(x0, x); x1 = Math.Max(x1, x); y0 = Math.Min(y0, y); y1 = Math.Max(y1, y); }
                    if (x1 < 0) { x0 = y0 = x1 = y1 = 0; }
                }
                o.Write(new byte[] { 0x21, 0xF9, 4, 0x04 }); o.Write((ushort)(ms[f] / 10)); o.Write((byte)0); o.Write((byte)0);
                o.Write((byte)0x2C);
                o.Write((ushort)x0); o.Write((ushort)y0); o.Write((ushort)(x1 - x0 + 1)); o.Write((ushort)(y1 - y0 + 1)); o.Write((byte)0);
                var index = new byte[(x1 - x0 + 1) * (y1 - y0 + 1)];
                int n = 0;
                for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++)
                {
                    int c = px[y * w + x];
                    byte at;
                    if (!cache.TryGetValue(c, out at)) cache[c] = at = Nearest(palette, c);
                    index[n++] = at;
                }
                Lzw(o, index);
                before = px;
            }
            o.Write((byte)0x3B);
        }
        return palette.Length;
    }

    static int Distance(int a, int b)
    {
        int r = ((a >> 16) & 255) - ((b >> 16) & 255), g = ((a >> 8) & 255) - ((b >> 8) & 255), l = (a & 255) - (b & 255);
        return r * r + g * g + l * l;
    }

    static byte Nearest(int[] palette, int c)
    {
        int best = 0;
        for (int i = 1; i < palette.Length; i++) if (Distance(palette[i], c) < Distance(palette[best], c)) best = i;
        return (byte)best;
    }

    // The most used colours, leaving out ones too close to those already taken, so that at most 256 remain.
    static int[] Palette(List<int[]> frames, int keep)
    {
        var count = new Dictionary<int, int>();
        foreach (var f in frames) foreach (int c in f) { int n; count.TryGetValue(c, out n); count[c] = n + 1; }
        var order = count.OrderByDescending(p => p.Value).Select(p => p.Key).ToList();
        for (int apart = 0; ; apart += 4)
        {
            var taken = new List<int> { keep };
            foreach (int c in order)
            {
                if (taken.All(t => Distance(t, c) > apart)) taken.Add(c);
                if (taken.Count > 256) break;
            }
            if (taken.Count <= 256) return taken.ToArray();
        }
    }

    static void Lzw(BinaryWriter o, byte[] data)
    {
        const int Clear = 256, End = 257;
        o.Write((byte)8);
        var block = new List<byte>();
        int bits = 0, held = 0, size = 9, next = End + 1;
        var codes = new Dictionary<int, int>();
        Action<int> put = code =>
        {
            held |= code << bits; bits += size;
            while (bits >= 8)
            {
                block.Add((byte)held); held >>= 8; bits -= 8;
                if (block.Count == 255) { o.Write((byte)255); o.Write(block.ToArray()); block.Clear(); }
            }
        };
        put(Clear);
        int prefix = data[0];
        for (int i = 1; i < data.Length; i++)
        {
            int key = (prefix << 8) | data[i], code;
            if (codes.TryGetValue(key, out code)) { prefix = code; continue; }
            put(prefix);
            if (next == 4096) { put(Clear); codes.Clear(); next = End + 1; size = 9; }
            else { if (next == 1 << size) size++; codes[key] = next++; }
            prefix = data[i];
        }
        put(prefix);
        put(End);
        if (bits > 0) { block.Add((byte)held); }
        if (block.Count > 0) { o.Write((byte)block.Count); o.Write(block.ToArray()); }
        o.Write((byte)0);
    }
}
'@

[LaunchImages]::Draw((Resolve-Path $Out).Path)
