import java.net.*;
import java.io.*;

public class Probe {
    static void go(String url, String agent) {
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
            System.out.println(code + " " + c.getContentType() + " " + b.length + " | " + url.substring(0, Math.min(90, url.length())) + " | " + s.substring(0, Math.min(260, s.length())));
        } catch (Exception e) {
            System.out.println("ERR " + e + " | " + url);
        }
    }

    public static void main(String[] a) throws Exception {
        String q = URLEncoder.encode("Остров сокровищ Стивенсон", "UTF-8");
        String app = "WikiFlerty/1.0 (Android reader; contact: wikiflerty@app)";
        String web = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
        String[] urls = {
            "https://api.litres.ru/foundation/api/search?q=" + q + "&limit=12&types=text_book",
            "https://api.litres.ru/foundation/api/search?q=" + q + "&limit=24&types=text_book&types=audiobook",
            "https://api.fantlab.ru/search-works?q=" + q + "&page=1&onlymatches=1",
            "https://api.fantlab.ru/work/55294/extended",
            "https://www.googleapis.com/books/v1/volumes?maxResults=8&printType=books&country=US&q=" + q,
            "https://openlibrary.org/search.json?limit=15&fields=title,author_name,cover_i&q=" + q,
            "https://ru.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrlimit=6&prop=pageimages%7Cextracts&piprop=thumbnail&pithumbsize=600&exintro=1&explaintext=1&exlimit=6&gsrsearch=" + q,
            "https://www.livelib.ru/find/" + q,
            "https://books.yandex.ru/search?q=" + q,
            "https://itunes.apple.com/search?media=ebook&country=ru&limit=10&term=" + q,
            "https://itunes.apple.com/search?media=ebook&country=us&limit=10&term=treasure+island",
        };
        for (String agent : new String[]{app, web}) {
            System.out.println("== " + agent);
            for (String u : urls) go(u, agent);
        }
    }
}
