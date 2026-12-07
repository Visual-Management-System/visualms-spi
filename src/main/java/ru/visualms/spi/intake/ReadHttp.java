package ru.visualms.spi.intake;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * GET over http(s), given by the core: the plugin needs no HTTP or JSON library of its own. It only reads — there is
 * no other method, and a plugin must not write to the source by any other means. The core applies timeouts, retries
 * with a pause, the request limit of the instance and the run's cancellation; redirects are not followed. A failure
 * is an {@link IntakeException} with a message for the administrator. Since 1.5
 * <p>
 * JSON comes back as {@code Map<String, Object>} (keys in their order), {@code List<Object>}, {@code String},
 * {@code BigDecimal}, {@code Boolean} or null.
 */
public interface ReadHttp {

    /** The parsed JSON body. */
    Object json(Request request);

    /** The body as text (XML, CSV…). */
    String text(Request request);

    /**
     * An OData collection page by page: the rows of {@code value} (v4, 1С) or {@code d.results} (v2, SAP), following
     * {@code @odata.nextLink} / {@code __next}. Add {@code $orderby} to the query: without it 1С pages repeat and miss
     * rows.
     */
    void odata(Request request, Consumer<List<Map<String, Object>>> page);

    /** Every row of an OData collection; for big ones prefer {@link #odata(Request, Consumer)}. */
    default List<Map<String, Object>> odata(Request request) {
        List<Map<String, Object>> rows = new ArrayList<>();
        odata(request, rows::addAll);
        return rows;
    }

    /**
     * A request.
     *
     * @param base    the address of the source from the settings, {@code https://1c.example/base/odata/standard.odata}
     * @param path    added to the base; may hold Cyrillic (1С names), the core encodes it:
     *                {@code Document_ПоступлениеНаРасчетныйСчет}
     * @param query   the query as the source expects it, not yet encoded; null — none:
     *                {@code $filter=Posted eq true&$orderby=Ref_Key}
     * @param headers further headers; {@code Accept: application/json} is set by the core
     * @param auth    null — none
     * @param timeout null — the core's default
     */
    record Request(String base, String path, String query, Map<String, String> headers, Auth auth,
                   Duration timeout) {

        public Request {
            Objects.requireNonNull(base, "base");
            path = path == null ? "" : path;
            headers = headers == null ? Map.of() : Map.copyOf(headers);
        }

        public static Request of(String base, String path) {
            return new Request(base, path, null, null, null, null);
        }

        public Request query(String q) {
            return new Request(base, path, q, headers, auth, timeout);
        }

        public Request header(String name, String value) {
            Map<String, String> h = new LinkedHashMap<>(headers);
            h.put(name, value);
            return new Request(base, path, query, h, auth, timeout);
        }

        /** Basic authentication; a blank user — none. */
        public Request basic(String user, String password) {
            return new Request(base, path, query, headers,
                    user == null || user.isBlank() ? null : new Auth(Auth.Scheme.BASIC, user, password), timeout);
        }

        /** {@code Authorization: Bearer}; a blank token — none. */
        public Request bearer(String token) {
            return new Request(base, path, query, headers,
                    token == null || token.isBlank() ? null : new Auth(Auth.Scheme.BEARER, null, token), timeout);
        }

        public Request timeout(Duration t) {
            return new Request(base, path, query, headers, auth, t);
        }
    }

    record Auth(Scheme scheme, String user, String secret) {

        public enum Scheme { BASIC, BEARER }

        public Auth {
            Objects.requireNonNull(scheme, "scheme");
        }

        @Override
        public String toString() {
            return "Auth[" + scheme + ", " + user + "]";
        }
    }
}
