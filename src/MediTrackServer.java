import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class MediTrackServer {

    static class Equipment {
        int id, interval, breakdowns;
        String name, dept, state;
        boolean critical;
        LocalDate lastService;

        long daysLeft() {
            return ChronoUnit.DAYS.between(LocalDate.now(), lastService.plusDays(interval));
        }
        String status() {
            long d = daysLeft();
            return d < 0 ? "Overdue" : d <= 15 ? "Due soon" : "OK";
        }
        // Higher score = attend first
        long priority() {
            long d = daysLeft(), score = breakdowns * 10;
            if (d < 0) score += 30 + Math.min(-d, 30);
            else if (d <= 15) score += 15;
            if (!state.equals("Working")) score += 25;
            return critical ? score * 2 : score;
        }
        String toJson() {
            return String.format(
                "{\"id\":%d,\"name\":\"%s\",\"dept\":\"%s\",\"critical\":%b,\"state\":\"%s\","
              + "\"status\":\"%s\",\"daysLeft\":%d,\"breakdowns\":%d,\"priority\":%d}",
                id, escape(name), escape(dept), critical, state, status(), daysLeft(), breakdowns, priority());
        }
        String toLine() {
            return String.join("\t", "" + id, name, dept, "" + critical, state,
                    "" + lastService, "" + interval, "" + breakdowns);
        }
    }

    static final Path DATA = Path.of("data.tsv");
    static final List<Equipment> items = new ArrayList<>();
    static int nextId = 1;

    public static void main(String[] args) throws IOException {
        load();
        // A hosting service sets PORT; on your own laptop it stays private on 8080
        String port = System.getenv("PORT");
        InetSocketAddress address = port == null
                ? new InetSocketAddress("localhost", 8080)
                : new InetSocketAddress("0.0.0.0", Integer.parseInt(port));
        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/api/", MediTrackServer::api);
        server.createContext("/", MediTrackServer::files);
        server.start();
        System.out.println("MediTrack running on port " + address.getPort());
    }

    static void api(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        try {
            if (path.equals("/api/equipment") && ex.getRequestMethod().equals("GET")) {
                List<Equipment> sorted = new ArrayList<>(items);
                sorted.sort(Comparator.comparingLong(Equipment::priority).reversed());
                StringJoiner json = new StringJoiner(",", "[", "]");
                sorted.forEach(e -> json.add(e.toJson()));
                send(ex, 200, "application/json", json.toString());
                return;
            }
            if (!ex.getRequestMethod().equals("POST")) {
                send(ex, 405, "text/plain", "Method not allowed");
                return;
            }
            Map<String, String> form = readForm(ex);
            if (path.equals("/api/equipment")) {
                add(form.get("name"), form.get("dept"), LocalDate.parse(form.get("lastService")),
                        Integer.parseInt(form.get("interval")), form.containsKey("critical"));
            } else {
                int id = Integer.parseInt(form.get("id"));
                Equipment e = items.stream().filter(x -> x.id == id).findFirst().orElseThrow();
                switch (path) {
                    case "/api/complaint" -> { e.state = "Open"; e.breakdowns++; }
                    case "/api/progress" -> e.state = "In progress";
                    case "/api/fixed" -> e.state = "Working";
                    case "/api/service" -> e.lastService = LocalDate.now();
                    case "/api/delete" -> items.remove(e);
                    default -> throw new IllegalArgumentException("Unknown action");
                }
            }
            save();
            send(ex, 200, "text/plain", "Saved");
        } catch (RuntimeException err) {
            send(ex, 400, "text/plain", "Check the details and try again");
        }
    }

    static void add(String name, String dept, LocalDate last, int interval, boolean critical) {
        if (name.isBlank() || dept.isBlank() || interval < 1 || last.isAfter(LocalDate.now()))
            throw new IllegalArgumentException("Invalid equipment");
        Equipment e = new Equipment();
        e.id = nextId++;
        e.name = clean(name);
        e.dept = clean(dept);
        e.lastService = last;
        e.interval = interval;
        e.critical = critical;
        e.state = "Working";
        items.add(e);
    }

    static void load() throws IOException {
        if (!Files.exists(DATA)) {
            LocalDate today = LocalDate.now();
            add("Ventilator", "ICU", today.minusDays(100), 90, true);
            add("ECG machine", "Cardiology", today.minusDays(170), 180, false);
            add("Slit lamp", "Ophthalmology", today.minusDays(30), 180, false);
            return;
        }
        for (String line : Files.readAllLines(DATA)) {
            String[] p = line.split("\t");
            Equipment e = new Equipment();
            e.id = Integer.parseInt(p[0]);
            e.name = p[1];
            e.dept = p[2];
            e.critical = Boolean.parseBoolean(p[3]);
            e.state = p[4];
            e.lastService = LocalDate.parse(p[5]);
            e.interval = Integer.parseInt(p[6]);
            e.breakdowns = Integer.parseInt(p[7]);
            items.add(e);
            nextId = Math.max(nextId, e.id + 1);
        }
    }

    static void save() throws IOException {
        List<String> lines = new ArrayList<>();
        items.forEach(e -> lines.add(e.toLine()));
        Files.write(DATA, lines);
    }

    static Map<String, String> readForm(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> form = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2)
                form.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return form;
    }

    static void files(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        String type = switch (path) {
            case "/index.html" -> "text/html";
            case "/style.css" -> "text/css";
            case "/script.js" -> "text/javascript";
            default -> null;
        };
        if (type == null) send(ex, 404, "text/plain", "Not found");
        else send(ex, 200, type, Files.readString(Path.of("web" + path)));
    }

    static void send(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    static String clean(String s) {
        return s.replaceAll("\\p{Cntrl}", " ").trim();
    }

    static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
