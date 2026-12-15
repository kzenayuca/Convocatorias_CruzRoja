import groovy.json.JsonSlurper
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.YearMonth
import java.time.ZoneId

// Compile/cache once in the setup thread, without a network request or JTL sample.
if (Parameters.trim() == 'warmup') {
    SampleResult.setIgnore()
    return
}

// Only demo data on the fresh backend started by the Python build helper.
def base = props.getProperty('base')
if (!(base ==~ /http:\/\/127\.0\.0\.1:\d+/)) {
    throw new IllegalArgumentException('Solo se admite el backend temporal de loopback')
}
def client = vars.getObject('client')
if (client == null) {
    client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    vars.putObject('client', client)
}
def action = Parameters.trim()
def paths = [
    login: '/api/v1/auth/login',
    list: '/api/v1/callouts?page=0&size=5',
    detail: '/api/v1/callouts/' + vars.get('calloutId'),
    hours: '/api/v1/attendance/hours?month=' + YearMonth.now(ZoneId.of('America/Lima'))
]
def request = HttpRequest.newBuilder(URI.create(base + paths[action])).timeout(Duration.ofSeconds(10))
if (action == 'login') {
    request.header('Content-Type', 'application/json').POST(HttpRequest.BodyPublishers.ofString(
        '{"email":"jefatura@demo.pe","password":"convocatorias"}'))
} else {
    def token = vars.get('accessToken')
    if (!token) throw new IllegalStateException('Login previo sin token')
    request.header('Authorization', 'Bearer ' + token).GET()
}
try {
    def response = client.send(request.build(), HttpResponse.BodyHandlers.ofString())
    def data = new JsonSlurper().parseText(response.body())
    assert response.statusCode() == 200
    switch (action) {
        case 'login':
            assert data.accessToken instanceof String && data.tokenType == 'Bearer'
            vars.put('accessToken', data.accessToken)
            break
        case 'list':
            assert data.items instanceof List && !data.items.empty
            assert data.items.size() <= 5 && data.totalItems >= data.items.size()
            vars.put('calloutId', data.items[0].id.toString())
            break
        case 'detail':
            assert data.id.toString() == vars.get('calloutId') && data.title
            break
        case 'hours':
            assert data.hours instanceof Number && data.month
            break
    }
    SampleResult.setResponseCode('200')
    SampleResult.setResponseMessage('Contrato validado')
    SampleResult.setSuccessful(true)
} catch (Exception | AssertionError error) {
    // Do not put response bodies/JWT in the JTL or logs.
    SampleResult.setResponseCode('FAIL')
    SampleResult.setResponseMessage('HTTP o contrato invalido: ' + action)
    SampleResult.setSuccessful(false)
}
