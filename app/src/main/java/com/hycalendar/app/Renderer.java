package com.hycalendar.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** 월 달력을 Canvas에 그린다. 앱 화면과 위젯이 같이 쓴다. (오늘근무 스타일) */
final class Renderer {
    private Renderer() {}

    static final int SINGLE = 0, COUPLE = 1, FOUR = 2;
    private static final String[] DOW = {"일", "월", "화", "수", "목", "금", "토"};

    static final class Grid {
        float hdr, cw, ch; int rows, offset; YearMonth ym; boolean monStart;
        float[] mTop; float lineH;   // 주(행)별 메모 영역 시작 y, 메모 한 줄 높이 (기간 메모 띠 위치용)

        LocalDate dateAt(int row, int col) { return ym.atDay(1).plusDays((long) row * 7 + col - offset); }

        LocalDate cellAt(float x, float y) {
            if (y < hdr || cw <= 0 || ch <= 0) return null;
            int col = (int) (x / cw), row = (int) ((y - hdr) / ch);
            if (col < 0 || col > 6 || row < 0 || row >= rows) return null;
            return dateAt(row, col);
        }
    }

    static Grid grid(int w, int h, YearMonth ym, Opts o) {
        Grid g = new Grid();
        g.ym = ym; g.monStart = o.monStart;
        int dow = ym.atDay(1).getDayOfWeek().getValue();
        g.offset = o.monStart ? dow - 1 : dow % 7;
        g.rows = o.fixed6 ? 6 : (g.offset + ym.lengthOfMonth() + 6) / 7;
        g.cw = w / 7f;
        g.hdr = Math.min(h * 0.055f, g.cw * 0.42f);
        g.ch = (h - g.hdr) / g.rows;
        g.mTop = new float[g.rows];
        return g;
    }

    private static final class Line { String t; int color, bg; boolean fit; Line(String t, int c) { this.t = t; this.color = c; } Line(String t, int c, int bg) { this.t = t; this.color = c; this.bg = bg; } }

    // ===== 부부 / 4개조: 주 단위 표 (날짜 줄 + 조별 줄) =====
    private static final class GL {
        float labelW, cw, hdrH, rowH, rowH4, gap, dateH; int weeks, offset, per;
        float blockH() { return dateH + per * rowH + gap; }
    }

    private static GL gl(int w, int h, YearMonth ym, Opts o) {
        GL g = new GL();
        g.per = o.mode == COUPLE ? 2 : 4;
        int dow = ym.atDay(1).getDayOfWeek().getValue();
        g.offset = o.monStart ? dow - 1 : dow % 7;
        g.weeks = o.fixed6 ? 6 : (g.offset + ym.lengthOfMonth() + 6) / 7;
        g.labelW = w * 0.115f;
        g.cw = (w - g.labelW) / 7f;
        g.gap = h * 0.005f;
        float rowH = (h - g.weeks * g.gap) / (0.55f + g.weeks * (0.5f + g.per));
        g.rowH = Math.min(rowH, g.cw * 1.1f);
        g.rowH4 = Math.min((h - g.weeks * g.gap) / (0.55f + g.weeks * 4.5f), g.cw * 1.1f);
        g.hdrH = g.rowH * 0.55f;
        g.dateH = g.rowH * 0.5f;
        return g;
    }

    /** 터치 위치의 날짜 (모드에 맞는 배치 기준) */
    static LocalDate cellAt(int w, int h, YearMonth ym, Opts o, float x, float y) {
        if (o.widgetStyle || o.mode == SINGLE) return grid(w, h, ym, o).cellAt(x, y);
        GL g = gl(w, h, ym, o);
        if (x < g.labelW || y < g.hdrH) return null;
        int col = (int) ((x - g.labelW) / g.cw);
        int week = (int) ((y - g.hdrH) / g.blockH());
        if (col < 0 || col > 6 || week < 0 || week >= g.weeks) return null;
        return ym.atDay(1).plusDays((long) week * 7 + col - g.offset);
    }

    private static void drawGroups(Context ctx, Canvas c, int w, int h, YearMonth ym, Opts o) {
        Theme th = o.theme;
        GL g = gl(w, h, ym, o);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (o.drawBg) c.drawColor(th.bg);
        LocalDate today = LocalDate.now();
        LocalDate first = ym.atDay(1);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(g.hdrH * 0.62f);
        for (int i = 0; i < 7; i++) {
            int d = o.monStart ? (i + 1) % 7 : i;
            p.setColor(d == 0 ? th.sun : d == 6 ? th.sat : th.fg);
            c.drawText(DOW[d], g.labelW + g.cw * i + g.cw / 2, g.hdrH * 0.78f, p);
        }

        for (int wk = 0; wk < g.weeks; wk++) {
            float y0 = g.hdrH + wk * g.blockH();
            // 조별 줄 배경 + 라벨
            for (int r = 0; r < g.per; r++) {
                int grp = o.mode == COUPLE ? (r == 0 ? o.me : o.mate) : r + 1;
                boolean isMe = o.mode == COUPLE ? r == 0 : grp == o.me;
                boolean isMate = o.mode == COUPLE ? r == 1 : grp == o.mate;
                float ry = y0 + g.dateH + r * g.rowH;
                int tint = isMe ? o.meTint : isMate ? o.mateTint : 0;
                if (tint != 0) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(tint);
                    c.drawRect(0, ry, w, ry + g.rowH, p);
                }
                p.setStyle(Paint.Style.FILL);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(Typeface.DEFAULT);
                p.setColor(tint != 0 ? 0xFF222222 : th.fg);   // 고정 배경색 위 글자는 항상 어둡게
                String lab = o.mode == COUPLE ? (r == 0 ? "나" : "배우자") : (grp == 5 ? "통상" : grp + "조");
                p.setTextSize(Math.min(g.rowH * 0.4f, g.labelW * (lab.length() > 2 ? 0.34f : 0.46f)));
                c.drawText(lab, g.labelW / 2, ry + g.rowH * 0.5f + p.getTextSize() * 0.35f, p);
            }
            // 요일별 칸
            for (int col = 0; col < 7; col++) {
                LocalDate date = first.plusDays((long) wk * 7 + col - g.offset);
                boolean inMonth = date.getMonthValue() == ym.getMonthValue();
                float cx = g.labelW + col * g.cw;
                int save = -1;
                if (!inMonth) save = c.saveLayerAlpha(cx, y0, cx + g.cw, y0 + g.blockH(), 85);

                String hol = o.holiday ? Holidays.name(date) : "";
                int rd = date.getDayOfWeek().getValue() % 7;
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(Typeface.DEFAULT);
                p.setTextAlign(Paint.Align.CENTER);
                p.setColor((!hol.isEmpty() || rd == 0) ? th.sun : rd == 6 ? th.sat : th.fg);
                float dsz = Math.min(g.dateH * 0.66f, g.cw * 0.34f) * o.dateSize;
                p.setTextSize(dsz);
                c.drawText(String.valueOf(date.getDayOfMonth()), cx + g.cw / 2, y0 + g.dateH * 0.5f + dsz * 0.36f, p);

                List<String> keys = Store.useKeysOn(date, 0), mkeys = Store.useKeysOn(date, 1);
                boolean off = LeaveCore.isOff(keys), moff = LeaveCore.isOff(mkeys);
                String offLabel = LeaveCore.offLabel(keys), moffLabel = LeaveCore.offLabel(mkeys);
                for (int r = 0; r < g.per; r++) {
                    int grp = o.mode == COUPLE ? (r == 0 ? o.me : o.mate) : r + 1;
                    boolean isMe = o.mode == COUPLE ? r == 0 : grp == o.me;
                    boolean isMate = o.mode == COUPLE ? r == 1 : grp == o.mate;
                    float cs = Math.min(g.rowH4 * 0.74f, g.cw * 0.62f) * o.shiftSize;
                    cs = Math.min(cs, g.rowH * 0.92f);
                    float ry = y0 + g.dateH + r * g.rowH;
                    boolean lo = isMe ? off : isMate && moff;
                    drawChip(c, p, th, cx + g.cw / 2, ry + (g.rowH - cs) / 2f, cs, g.cw * 0.92f,
                            ShiftCore.typeFor(grp, date), lo, isMe ? offLabel : moffLabel, 0, o.shape, isMe ? th.orange : mateLeaveColor());
                }
                if (save >= 0) c.restoreToCount(save);
            }
            // 구분선
            p.setStyle(Paint.Style.FILL);
            if (o.lines) {
                p.setColor(th.line);
                for (int r = 0; r <= g.per; r++) {
                    float ly = y0 + g.dateH + r * g.rowH;
                    c.drawRect(0, ly - 0.5f, w, ly + 0.5f, p);
                }
                c.drawRect(g.labelW - 0.5f, y0 + g.dateH, g.labelW + 0.5f, y0 + g.dateH + g.per * g.rowH, p);
            }
            p.setColor(th.page);
            c.drawRect(0, y0 + g.dateH + g.per * g.rowH, w, y0 + g.blockH(), p);
            // 오늘: 그 주 세로 테두리
            for (int col = 0; col < 7; col++) {
                if (!first.plusDays((long) wk * 7 + col - g.offset).equals(today)) continue;
                float cx = g.labelW + col * g.cw;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(3f, g.cw * 0.03f));
                p.setColor(th.todayStroke);
                c.drawRect(cx + 1.5f, y0 + 1.5f, cx + g.cw - 1.5f, y0 + g.dateH + g.per * g.rowH - 1.5f, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    static void draw(Context ctx, Canvas c, int w, int h, YearMonth ym, Opts o) {
        if (!o.widgetStyle && o.mode != SINGLE) { drawGroups(ctx, c, w, h, ym, o); return; }
        Theme th = o.theme;
        Grid g = grid(w, h, ym, o);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (o.drawBg) c.drawColor(th.bg);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(g.hdr * 0.58f);
        for (int i = 0; i < 7; i++) {
            int d = o.monStart ? (i + 1) % 7 : i;
            p.setColor(d == 0 ? th.sun : d == 6 ? th.sat : th.fg);
            c.drawText(DOW[d], g.cw * i + g.cw / 2, g.hdr * 0.74f, p);
        }

        LocalDate today = LocalDate.now();
        for (int r = 0; r < g.rows; r++) {
            List<Seg> segs = (o.showMemo && o.mode != FOUR) ? weekSegs(g, r) : new ArrayList<Seg>();
            int lanes = 0;
            for (Seg sg : segs) lanes = Math.max(lanes, sg.lane + 1);
            for (int col = 0; col < 7; col++) {
                LocalDate date = g.dateAt(r, col);
                boolean inMonth = date.getMonthValue() == ym.getMonthValue();
                float cx = col * g.cw, cy = g.hdr + r * g.ch;
                int save = -1;
                if (!inMonth) {
                    if (!o.widgetStyle) {
                        p.setStyle(Paint.Style.FILL);
                        p.setColor(Theme.blend(th.bg, th.fg, th.dark ? 0.07f : 0.04f));
                        c.drawRect(cx, cy, cx + g.cw, cy + g.ch, p);
                    }
                    save = c.saveLayerAlpha(cx, cy, cx + g.cw, cy + g.ch, 85);
                }
                drawCell(c, p, o, th, g, date, cx, cy, date.equals(today), r, lanes);
                if (save >= 0) c.restoreToCount(save);
            }
            drawBands(c, p, o, th, g, r, segs);
        }

        if (o.lines && !o.widgetStyle) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, g.cw * 0.008f));
            p.setColor(th.line);
            for (int r = 0; r <= g.rows; r++) c.drawLine(0, g.hdr + r * g.ch, w, g.hdr + r * g.ch, p);
            for (int k = 1; k < 7; k++) c.drawLine(k * g.cw, g.hdr, k * g.cw, h, p);
            p.setStyle(Paint.Style.FILL);
        }

        // 오늘 칸: 영역 전체를 파란 테두리로
        for (int r = 0; r < g.rows; r++) {
            for (int col = 0; col < 7; col++) {
                if (!g.dateAt(r, col).equals(today)) continue;
                float cx = col * g.cw, cy = g.hdr + r * g.ch;
                p.setStyle(Paint.Style.FILL);
                p.setColor(th.todayFill);
                c.drawRect(cx, cy, cx + g.cw, cy + g.ch, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(3f, g.cw * 0.03f));
                p.setColor(th.todayStroke);
                c.drawRect(cx + 1.5f, cy + 1.5f, cx + g.cw - 1.5f, cy + g.ch - 1.5f, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    private static void drawCell(Canvas c, Paint p, Opts o, Theme th, Grid g, LocalDate date, float cx, float cy, boolean isToday, int row, int lanes) {
        float cw = g.cw, ch = g.ch, pad = cw * 0.07f;
        boolean ws = o.widgetStyle;
        String hol = o.holiday ? Holidays.name(date) : "";
        int realDow = date.getDayOfWeek().getValue() % 7;
        int dateColor = (!hol.isEmpty() || realDow == 0) ? th.sun : realDow == 6 ? th.sat : th.fg;

        float dateSz = cw * (ws ? 0.17f : 0.19f) * o.dateSize;
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT);
        float baseline = cy + pad * 0.7f + dateSz * 0.92f;

        if (!ws) {
            // 공휴일: 날짜 줄에 분홍 띠 + 이름
            if (!hol.isEmpty()) {
                p.setColor(th.band);
                c.drawRect(cx + 1, cy + 1, cx + cw - 1, baseline + dateSz * 0.28f, p);
            }
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(dateSz);
            p.setColor(dateColor);
            String ds = String.valueOf(date.getDayOfMonth());
            c.drawText(ds, cx + pad, baseline, p);
            if (!hol.isEmpty()) {
                float x0 = cx + pad + p.measureText(ds) + cw * 0.05f;
                float avail = cx + cw - pad * 0.6f - x0;
                float sz = dateSz * 0.72f;
                p.setTextSize(sz);
                float wd = p.measureText(hol);
                if (wd > avail && avail > 0) { sz = Math.max(dateSz * 0.4f, sz * avail / wd); p.setTextSize(sz); }
                p.setColor(th.sun);
                c.drawText(hol, x0, baseline, p);
            } else if (o.lunar > 0) {
                Lunar.Res lr = Lunar.of(date);
                if (o.lunar == 2 || lr.d == 1 || lr.d == 15) {
                    p.setTextAlign(Paint.Align.RIGHT);
                    p.setTextSize(dateSz * 0.62f);
                    p.setColor(th.sub);
                    c.drawText((lr.leap ? "윤" : "") + lr.m + "." + lr.d, cx + cw - pad * 0.8f, baseline - dateSz * 0.05f, p);
                }
            }
        } else {
            // 위젯: 날짜 가운데, 공휴일은 같은 줄에 작게
            String ds = String.format("%02d", date.getDayOfMonth());
            if (!hol.isEmpty()) ds = ds + " " + hol;
            else if (o.lunar > 0) {
                Lunar.Res lr = Lunar.of(date);
                if (o.lunar == 2 || lr.d == 1 || lr.d == 15) ds = ds + " " + lr.m + "." + lr.d;
            }
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            float sz = dateSz;
            p.setTextSize(sz);
            float wd = p.measureText(ds);
            float avail = cw - pad;
            if (wd > avail) { sz = Math.max(dateSz * 0.45f, sz * avail / wd); p.setTextSize(sz); }
            p.setColor(dateColor);
            c.drawText(ds, cx + cw / 2, baseline, p);
            p.setTypeface(Typeface.DEFAULT);
        }

        float cursor = baseline + dateSz * 0.3f + o.gapDS * cw * 0.5f;
        float bottom = cy + ch - pad * 0.6f;

        // 근태
        List<Store.Use> uses = Store.usesOn(date);
        List<String> keys = new ArrayList<>();
        for (Store.Use u : uses) keys.add(u.key);
        boolean off = LeaveCore.isOff(keys);
        String offLabel = LeaveCore.offLabel(keys);
        List<String> mkeys = Store.useKeysOn(date, 1);
        boolean moff = LeaveCore.isOff(mkeys);
        String moffLabel = LeaveCore.offLabel(mkeys);

        List<int[]> rowsDef = new ArrayList<>();
        float baseChip;
        if (o.mode == SINGLE) { rowsDef.add(new int[]{o.me, 1}); baseChip = cw * 0.40f * o.shiftSize; }
        else if (o.mode == COUPLE) { rowsDef.add(new int[]{o.me, 1}); rowsDef.add(new int[]{o.mate, 2}); baseChip = cw * 0.36f * o.shiftSize; }
        else { for (int gr = 1; gr <= 4; gr++) rowsDef.add(new int[]{gr, gr == o.me ? 1 : gr == o.mate ? 2 : 0}); baseChip = cw * 0.25f * o.shiftSize; }

        float memoSz = cw * 0.165f * o.memoSize;
        float lineH = memoSz * 1.22f;
        float reserve = (o.showMemo && o.mode != FOUR) ? lineH * (2 + lanes) : 0f;
        float rowGap = cw * 0.02f;
        float[] hs = new float[rowsDef.size()];
        float total = 0;
        for (int i = 0; i < hs.length; i++) {
            hs[i] = baseChip * ((o.mode == COUPLE && rowsDef.get(i)[1] == 2) ? o.mateScale : 1f);
            total += hs[i] + rowGap;
        }
        float avail = bottom - cursor - reserve;
        float scale = total > avail && avail > 0 ? Math.max(0.35f, avail / total) : 1f;
        for (int i = 0; i < hs.length; i++) {
            float chipH = hs[i] * scale;
            int[] rd = rowsDef.get(i);
            char type = ShiftCore.typeFor(rd[0], date);
            boolean leaveOff = rd[1] == 1 ? off : rd[1] == 2 && moff;
            int ring = o.mode != SINGLE ? (rd[1] == 1 ? th.meRing : rd[1] == 2 ? th.mateRing : 0) : 0;
            if (o.mode == SINGLE && moff) {
                // 배우자가 근태(종일 휴무)를 등록한 날: 왼쪽에 내 근태/근무(크게), 오른쪽에 배우자 근태(작게)
                float left = cx + pad, right = cx + cw - pad, mid = cursor + chipH / 2f;
                float ph = chipH * 0.78f;
                drawPill(c, p, th, right, mid, ph * 0.8f, (right - left) * 0.46f, LeaveCore.label2(moffLabel), 0, true, mateLeaveColor());
                float sh = chipH;
                if (leaveOff) {
                    drawPill(c, p, th, left, mid, ph, (right - left) * 0.54f, LeaveCore.label2(offLabel), 0, false, th.orange);
                } else {
                    float mw = Math.min((right - left) * 0.54f, o.shape == 0 ? sh : sh * 1.5f);
                    drawChip(c, p, th, left + mw / 2f, cursor + (chipH - sh) / 2f, sh, mw, type, false, "", 0, o.shape, th.orange);
                }
            } else
            drawChip(c, p, th, cx + cw / 2, cursor, chipH, cw - 2 * pad, type, leaveOff, rd[1] == 2 ? moffLabel : offLabel, ring, o.shape, rd[1] == 2 ? mateLeaveColor() : th.orange);
            cursor += chipH + rowGap;
        }

        if (!o.showMemo) return;
        cursor += o.gapSM * cw * 0.5f;
        g.mTop[row] = cursor;
        g.lineH = lineH;
        cursor += lanes * lineH;   // 기간 메모 띠가 차지하는 줄만큼 아래로
        float remaining = bottom - cursor;
        int maxLines = (int) Math.floor(remaining / lineH);
        if (maxLines <= 0) return;
        List<Line> items = new ArrayList<>();
        for (Store.Use u : uses) {
            LeaveCore.Type t = LeaveCore.type(u.key);
            if (t != null && !t.off) { Line ln = new Line(t.label.replace(" ", ""), th.orange); ln.fit = true; items.add(ln); }  // 하루 휴무 종류는 근무 자리 표시만, 메모줄엔 안 나옴
        }
        // 배우자의 시간단위 근태: 내 근태 다음, 일반 메모보다 위
        if (o.mode != FOUR) {
            for (Store.Use u : Store.usesOn(date, 1)) {
                LeaveCore.Type t = LeaveCore.type(u.key);
                if (t != null && !t.off) { Line ln = new Line("배)" + t.label.replace(" ", ""), mateLeaveColor()); ln.fit = true; items.add(ln); }
            }
        }
        for (Memos.Memo mm : Memos.forDate(date)) {
            if (isBand(mm)) continue;   // 이틀 이상 메모는 띠로 그린다
            int col = mm.color != 0 ? mm.color : th.fg;
            for (String s : mm.text.split("\n")) if (!s.trim().isEmpty()) items.add(new Line(s.trim(), col, mm.bg));
        }

        p.setTypeface(Typeface.DEFAULT);
        p.setTextSize(memoSz);
        p.setTextAlign(ws ? Paint.Align.CENTER : Paint.Align.LEFT);
        float maxW = cw - 2 * pad;
        List<String> texts = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        List<Integer> bgs = new ArrayList<>();
        List<Float> scs = new ArrayList<>();
        for (Line ln : items) {
            if (ln.fit) {   // 근태 줄은 줄바꿈 없이 한 줄, 넘치면 글자를 줄여 맞춤
                float wd = p.measureText(ln.t);
                texts.add(ln.t); cols.add(ln.color); bgs.add(ln.bg);
                scs.add(wd > maxW && wd > 0 ? maxW / wd : 1f);
                continue;
            }
            for (String piece : wrap(p, ln.t, maxW)) { texts.add(piece); cols.add(ln.color); bgs.add(ln.bg); scs.add(1f); }
        }
        float tx = ws ? cx + cw / 2 : cx + pad;
        for (int i = 0; i < texts.size() && i < maxLines; i++) {
            String s = texts.get(i);
            if (i == maxLines - 1 && texts.size() > maxLines) s = cut(p, s + "…", maxW);
            if (bgs.get(i) != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(bgs.get(i));
                c.drawRect(cx + 1, cursor + i * lineH, cx + cw - 1, cursor + (i + 1) * lineH, p);
            }
            p.setColor(cols.get(i));
            p.setTextSize(memoSz * scs.get(i));
            c.drawText(s, tx, cursor + (i + 1) * lineH - memoSz * 0.25f, p);
            p.setTextSize(memoSz);
        }
    }

    /** 이틀 이상 이어지는 일반 메모는 날짜마다 글을 넣지 않고 시작~종료를 잇는 띠로 그린다 */
    static boolean isBand(Memos.Memo m) { return !m.repeats() && m.end != null && m.end.isAfter(m.start); }

    static int bandColor() { return Store.getI("band_color", 0xFFFFA57F); }

    private static final class Seg { Memos.Memo m; int a, b, lane; boolean sHere, eHere; }

    /** 한 주(행)에 걸친 기간 메모를 칸 위치와 줄(lane)로 배치한다 */
    private static List<Seg> weekSegs(Grid g, int r) {
        List<Seg> out = new ArrayList<>();
        LocalDate d0 = g.dateAt(r, 0), d6 = g.dateAt(r, 6);
        List<Memos.Memo> ms = new ArrayList<>();
        for (Memos.Memo m : Memos.all()) if (isBand(m) && !m.end.isBefore(d0) && !m.start.isAfter(d6)) ms.add(m);
        java.util.Collections.sort(ms, (x, y) -> {
            int c0 = x.start.compareTo(y.start);
            if (c0 != 0) return c0;
            int c1 = y.end.compareTo(x.end);
            return c1 != 0 ? c1 : x.id.compareTo(y.id);
        });
        int[] laneEnd = new int[16];
        java.util.Arrays.fill(laneEnd, -1);
        for (Memos.Memo m : ms) {
            Seg sg = new Seg();
            sg.m = m;
            LocalDate sd = m.start.isBefore(d0) ? d0 : m.start, ed = m.end.isAfter(d6) ? d6 : m.end;
            sg.a = (int) java.time.temporal.ChronoUnit.DAYS.between(d0, sd);
            sg.b = (int) java.time.temporal.ChronoUnit.DAYS.between(d0, ed);
            sg.sHere = !m.start.isBefore(d0);
            sg.eHere = !m.end.isAfter(d6);
            int lane = 0;
            while (lane < laneEnd.length - 1 && laneEnd[lane] >= sg.a) lane++;
            laneEnd[lane] = sg.b;
            sg.lane = lane;
            out.add(sg);
        }
        return out;
    }

    private static void drawBands(Canvas c, Paint p, Opts o, Theme th, Grid g, int r, List<Seg> segs) {
        if (segs.isEmpty()) return;
        float cw = g.cw, pad = cw * 0.07f;
        float memoSz = cw * 0.165f * o.memoSize;
        float lineH = g.lineH > 0 ? g.lineH : memoSz * 1.22f;
        float top0 = g.mTop[r];
        for (Seg sg : segs) {
            int fill = sg.m.bg != 0 ? sg.m.bg : bandColor();
            float y = top0 + sg.lane * lineH;
            float l = sg.a * cw + (sg.sHere ? pad * 0.4f : 0f);
            float rr = (sg.b + 1) * cw - (sg.eHere ? pad * 0.4f : 0f);
            float yy0 = y + lineH * 0.06f, yy1 = y + lineH * 0.94f;
            if (yy1 > g.hdr + (r + 1) * g.ch) continue;   // 칸 밖으로 넘치면 그리지 않는다
            RectF rc = new RectF(l, yy0, rr, yy1);
            p.setStyle(Paint.Style.FILL);
            p.setColor(fill);
            float rad = lineH * 0.18f;
            c.drawRoundRect(rc, rad, rad, p);
            // 둥근 모서리는 실제 시작·끝 쪽에만, 다음 주로 이어지는 쪽은 각지게
            if (!sg.sHere) c.drawRect(l, yy0, l + rad * 2, yy1, p);
            if (!sg.eHere) c.drawRect(rr - rad * 2, yy0, rr, yy1, p);
            // 글자: 이 주에서 띠가 시작되는 칸 왼쪽에, 띠 폭 안에서만
            String t = sg.m.text.replace("\n", " ").trim();
            if (t.isEmpty()) continue;
            p.setTypeface(Typeface.DEFAULT);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(memoSz);
            p.setColor(sg.m.color != 0 ? sg.m.color : Theme.onColor(fill));
            float maxW = rr - l - pad * 0.8f;
            String tt = cut(p, t, maxW);
            c.drawText(tt, l + pad * 0.5f, y + lineH - memoSz * 0.25f, p);
        }
    }

    static int mateLeaveColor() { return Store.getI("mate_leave", 0xFF7E57C2); }

    /** 두 글자 근태 알약. 왼쪽 정렬(alignRight=false) 또는 오른쪽 정렬. ring은 테두리 색(구분용) */
    private static void drawPill(Canvas c, Paint p, Theme th, float edge, float cy, float ph, float maxW,
                                 String label, int ring, boolean alignRight, int fill) {
        float pw = Math.min(maxW, ph * 1.55f);
        float l = alignRight ? edge - pw : edge;
        RectF rc = new RectF(l, cy - ph / 2, l + pw, cy + ph / 2);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(fill);
        c.drawRoundRect(rc, ph / 2, ph / 2, p);
        p.setColor(0xFFFFFFFF);
        float sz = ph * 0.56f;
        p.setTextSize(sz);
        float wd = p.measureText(label);
        if (wd > pw * 0.86f) { sz = sz * pw * 0.86f / wd; p.setTextSize(sz); }
        c.drawText(label, rc.centerX(), cy + sz * 0.35f, p);
        if (ring != 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, ph * 0.09f));
            p.setColor(ring);
            c.drawRoundRect(rc, ph / 2, ph / 2, p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setTypeface(Typeface.DEFAULT);
    }

    private static void drawChip(Canvas c, Paint p, Theme th, float mx, float top, float h, float maxW,
                                 char type, boolean leaveOff, String offLabel, int ring, int shape, int leaveFill) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float cy = top + h / 2f;
        if (leaveOff) {
            // 휴가 알약
            float pw = Math.min(maxW, h * (offLabel.length() > 2 ? 2.5f : 1.9f)), ph = h * 0.82f;
            RectF r = new RectF(mx - pw / 2, cy - ph / 2, mx + pw / 2, cy + ph / 2);
            p.setColor(leaveFill);
            c.drawRoundRect(r, ph / 2, ph / 2, p);
            p.setColor(0xFFFFFFFF);
            float sz = ph * 0.58f;
            p.setTextSize(sz);
            float wd = p.measureText(offLabel);
            if (wd > pw * 0.9f) { sz = sz * pw * 0.9f / wd; p.setTextSize(sz); }
            c.drawText(offLabel, mx, cy + sz * 0.35f, p);
        } else if (type == 'N' || type == 'X') {
            // 통상근무: 근무표시 없음
        } else if (type == 'O') {
            p.setColor(th.offText);
            p.setTextSize(h * 0.62f);
            c.drawText("휴", mx, cy + h * 0.22f, p);
        } else {
            int color = th.shiftColor(type);
            float w = shape == 0 ? h : Math.min(maxW, h * 1.5f);
            RectF r = new RectF(mx - w / 2, top, mx + w / 2, top + h);
            p.setColor(color);
            if (shape == 0) c.drawOval(r, p);
            else if (shape == 1) c.drawRoundRect(r, h * 0.3f, h * 0.3f, p);
            else c.drawRect(r, p);
            p.setColor(Theme.onColor(color));
            p.setTextSize(h * 0.58f);
            c.drawText(String.valueOf(type), mx, cy + h * 0.2f, p);
        }
        if (ring != 0 && !leaveOff && type != 'N' && type != 'X') {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, h * 0.09f));
            p.setColor(ring);
            c.drawCircle(mx, cy, h * 0.5f + p.getStrokeWidth() * 0.2f, p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setTypeface(Typeface.DEFAULT);
    }

    /** 글자 단위 줄바꿈 (한글은 띄어쓰기보다 글자 폭 기준이 읽기 좋다) */
    private static List<String> wrap(Paint p, String s, float maxW) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            int n = p.breakText(s, i, s.length(), true, maxW, null);
            if (n <= 0) n = 1;
            out.add(s.substring(i, i + n));
            i += n;
        }
        return out;
    }

    private static String cut(Paint p, String s, float maxW) {
        while (s.length() > 2 && p.measureText(s) > maxW) s = s.substring(0, s.length() - 2) + "…";
        return s;
    }
}
