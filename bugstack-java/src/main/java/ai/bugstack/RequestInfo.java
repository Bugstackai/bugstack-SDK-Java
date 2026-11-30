// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

/**
 * The request an error happened in. {@code route} is the route TEMPLATE the
 * framework matched ({@code /api/orders/{id}}), never the URL: Bugstack uses
 * it to find the code that handled the request, and a URL with ids in it
 * would split one bug into many.
 */
public final class RequestInfo {
    private final String route;
    private final String method;
    private final Integer statusCode;

    public RequestInfo(String route, String method, Integer statusCode) {
        this.route = route;
        this.method = method;
        this.statusCode = statusCode;
    }

    public static RequestInfo of(String route, String method) {
        return new RequestInfo(route, method, null);
    }

    public String route() { return route; }

    public String method() { return method; }

    public Integer statusCode() { return statusCode; }
}
