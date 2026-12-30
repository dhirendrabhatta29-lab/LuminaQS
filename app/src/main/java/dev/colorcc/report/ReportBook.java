package dev.colorcc.report;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ReportBook {
    private static final int MAX_ERROR = 2500;
    private static final int MAX_LINE = 400;
    private boolean dirty;
    private final int errorCap;
    private final int maxChars;
    private final int recentCap;
    private final int startCap;
    private final Map<String, String> facts = new LinkedHashMap();
    private final List<String> start = new ArrayList();
    private final ArrayDeque<Entry> recent = new ArrayDeque<>();
    private final ArrayDeque<String> errors = new ArrayDeque<>();

    private static final class Entry {
        int count = 1;
        final String text;

        Entry(String str) {
            this.text = str;
        }

        String shown() {
            int i = this.count;
            String str = this.text;
            if (i == 1) {
                return str;
            }
            return str + " (x" + i + ")";
        }
    }

    public ReportBook(int i, int i2, int i3, int i4) {
        this.startCap = i;
        this.recentCap = i2;
        this.errorCap = i3;
        this.maxChars = i4;
    }

    public static String oneUi(String str) {
        if (str == null || str.trim().isEmpty()) {
            return "unknown";
        }
        String strTrim = str.trim();
        try {
            int i = Integer.parseInt(strTrim);
            return (i / 10000) + "." + ((i / 100) % 100) + " (" + strTrim + ")";
        } catch (NumberFormatException unused) {
            return "unknown (" + strTrim + ")";
        }
    }

    public static String[] label(String str, String str2) {
        if (str2 == null) {
            str2 = "";
        }
        if (str2.startsWith("DynamicIsland: ")) {
            return new String[]{"island", str2.substring(15)};
        }
        if (str2.startsWith("ColorCC: ")) {
            return new String[]{"centre", str2.substring(9)};
        }
        if ("GlassPanel".equals(str)) {
            return new String[]{"volume", str2};
        }
        return "ColorCC".equals(str) ? new String[]{"colorcc", str2} : new String[]{str, str2};
    }

    public synchronized void fact(String str, String str2) {
        String strReplace = str2 == null ? "" : str2.replace('\n', ' ');
        if (strReplace.length() > MAX_LINE) {
            strReplace = strReplace.substring(0, MAX_LINE) + "...";
        }
        if (!strReplace.equals(this.facts.put(str, strReplace))) {
            this.dirty = true;
        }
    }

    public synchronized void line(long j, String str, String str2) {
        String[] strArrLabel = label(str, str2);
        String str3 = strArrLabel[0];
        String strSubstring = strArrLabel[1];
        int iIndexOf = strSubstring.indexOf(10);
        if (iIndexOf >= 0 && strSubstring.contains("\tat ")) {
            error(j, str3, strSubstring);
            return;
        }
        if (iIndexOf >= 0) {
            strSubstring = strSubstring.substring(0, iIndexOf);
        }
        add(stamp(j, str3, strSubstring));
    }

    public synchronized void error(long j, String str, String str2) {
        String[] strArrLabel = label(str, str2);
        String str3 = strArrLabel[0];
        String str4 = strArrLabel[1];
        int iIndexOf = str4.indexOf(10);
        add(stamp(j, str3, iIndexOf >= 0 ? str4.substring(0, iIndexOf) : str4));
        if (str4.length() > MAX_ERROR) {
            str4 = str4.substring(0, MAX_ERROR) + "\n...";
        }
        this.errors.addLast(stamp(j, str3, str4));
        while (this.errors.size() > this.errorCap) {
            this.errors.removeFirst();
        }
        this.dirty = true;
    }

    public synchronized boolean dirty() {
        return this.dirty;
    }

    public synchronized void clean() {
        this.dirty = false;
    }

    private void add(String str) {
        if (str.length() > MAX_LINE) {
            str = str.substring(0, MAX_LINE) + "...";
        }
        this.dirty = true;
        if (this.start.size() < this.startCap) {
            this.start.add(str);
            return;
        }
        Entry entryPeekLast = this.recent.peekLast();
        if (entryPeekLast != null && entryPeekLast.text.equals(str)) {
            entryPeekLast.count++;
            return;
        }
        this.recent.addLast(new Entry(str));
        while (this.recent.size() > this.recentCap) {
            this.recent.removeFirst();
        }
    }

    private static String stamp(long j, String str, String str2) {
        return String.format("%tT", Long.valueOf(j)) + " " + str + " " + str2;
    }

    public synchronized String render(String str, List<String[]> list) {
        StringBuilder sb = new StringBuilder(str);
        sb.append('\n');
        for (Map.Entry<String, String> entry : this.facts.entrySet()) {
            sb.append(entry.getKey());
            sb.append(' ');
            sb.append(entry.getValue());
            sb.append('\n');
        }
        for (String[] strArr : list) {
            sb.append("-- ");
            sb.append(strArr[0]);
            sb.append('\n');
            sb.append(strArr[1]);
            if (!strArr[1].endsWith("\n")) {
                sb.append('\n');
            }
        }
        if (!this.errors.isEmpty()) {
            sb.append("-- errors\n");
            Iterator<String> it = this.errors.iterator();
            while (it.hasNext()) {
                sb.append(it.next());
                sb.append('\n');
            }
        }
        ArrayList arrayList = new ArrayList();
        Iterator<Entry> it2 = this.recent.iterator();
        while (it2.hasNext()) {
            arrayList.add(it2.next().shown());
        }
        int length = (this.maxChars - sb.length()) - 70;
        if (length < 0) {
            String string = sb.toString();
            int length2 = string.length();
            int i = this.maxChars;
            if (length2 > i) {
                string = string.substring(0, i);
            }
            return string;
        }
        int iMax = Math.max(length / 2, length - size(arrayList));
        List<String> list2 = this.start;
        List<String> listHead = head(list2, Math.min(iMax, size(list2)));
        List<String> listTail = tail(arrayList, length - size(listHead));
        sb.append("-- start-up log\n");
        Iterator<String> it3 = listHead.iterator();
        while (it3.hasNext()) {
            sb.append(it3.next());
            sb.append('\n');
        }
        if (listHead.size() < this.start.size()) {
            sb.append("... (");
            sb.append(this.start.size() - listHead.size());
            sb.append(" start-up lines cut)\n");
        }
        sb.append("-- recent log\n");
        if (listTail.size() < arrayList.size()) {
            sb.append("... (");
            sb.append(arrayList.size() - listTail.size());
            sb.append(" older lines cut)\n");
        }
        Iterator<String> it4 = listTail.iterator();
        while (it4.hasNext()) {
            sb.append(it4.next());
            sb.append('\n');
        }
        int length3 = sb.length();
        int i2 = this.maxChars;
        return length3 > i2 ? sb.substring(0, i2) : sb.toString();
    }

    private static int size(List<String> list) {
        Iterator<String> it = list.iterator();
        int length = 0;
        while (it.hasNext()) {
            length += it.next().length() + 1;
        }
        return length;
    }

    private static List<String> head(List<String> list, int i) {
        ArrayList arrayList = new ArrayList();
        int length = 0;
        for (String str : list) {
            if (str.length() + length + 1 > i) {
                break;
            }
            length += str.length() + 1;
            arrayList.add(str);
        }
        return arrayList;
    }

    private static List<String> tail(List<String> list, int i) {
        ArrayDeque arrayDeque = new ArrayDeque();
        int length = 0;
        for (int size = list.size() - 1; size >= 0; size--) {
            String str = list.get(size);
            if (str.length() + length + 1 > i) {
                break;
            }
            length += str.length() + 1;
            arrayDeque.addFirst(str);
        }
        return new ArrayList(arrayDeque);
    }
}
