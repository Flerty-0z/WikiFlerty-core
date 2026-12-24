import java.net.*;
import java.io.*;

public class Probe {
    static void go(String url, String agent) {
        long t0 = System.currentTimeMillis();
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(9000);
            c.setReadTimeout(14000);
            if (agent != null) c.setRequestProperty("User-Agent", agent);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            byte[] b = in == null ? new byte[0] : in.readAllBytes();
            String s = new String(b, "UTF-8").replaceAll("\\s+", " ");
            System.out.println(code + " " + (System.currentTimeMillis() - t0) + "ms " + c.getContentType() + " " + b.length + " | " + url.substring(0, Math.min(90, url.length())) + " | " + s.substring(0, Math.min(260, s.length())));
        } catch (Exception e) {
            System.out.println("ERR " + e + " | " + url);
        }
    }

    public static void main(String[] a) throws Exception {
        String q = URLEncoder.encode("Остров сокровищ Стивенсон", "UTF-8");
        String app = "WikiFlerty/1.0 (Android reader; contact: wikiflerty@app)";
        String web = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
        String[] urls = {
            "https://cdn.litres.ru/pub/c/cover/72630757.jpg",
            "https://cdn.litres.ru/pub/c/cover_415/72630757.jpg",
            "https://www.litres.ru/pub/c/cover/72630757.jpg",
            "https://cv0.litres.ru/pub/c/cover/72630757.jpg",
            "https://api.litres.ru/foundation/api/arts/72630757",
            "https://fantlab.ru/images/editions/big/10000",
            "https://data.fantlab.ru/images/editions/big/10000",
            "https://covers.openlibrary.org/b/id/8231856-L.jpg",
            "https://books.google.com/books/content?id=zyTCAlFPjgYC&printsec=frontcover&img=1&zoom=1&fife=w600-h900",
        };
        for (String agent : new String[]{app, web}) {
            System.out.println("== " + agent);
            for (String u : urls) go(u, agent);
        }
    }
}
