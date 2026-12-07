<?php
header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(204);
    exit;
}

define('DB_HOST', 'fdb1028.awardspace.net');
define('DB_NAME', '4807462_campusdb');
define('DB_USER', '4807462_campusdb');
define('DB_PASS', 'admin@123');
define('TOKEN_SECRET', 'change-this-secret-before-deployment');

function db(): PDO
{
    static $pdo;
    if (!$pdo) {
        $pdo = new PDO(
            'mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=utf8mb4',
            DB_USER,
            DB_PASS,
            [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
             PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC]
        );
    }
    return $pdo;
}

function json_response(array $data, int $status = 200): void
{
    http_response_code($status);
    echo json_encode($data);
    exit;
}

function bearer_token(): ?string
{
    $formToken = $_POST['api_token'] ?? '';
    if (is_string($formToken) && $formToken !== '') {
        return $formToken;
    }
    $queryToken = $_GET['api_token'] ?? '';
    if (is_string($queryToken) && $queryToken !== '') {
        return $queryToken;
    }

    $headers = function_exists('getallheaders') ? getallheaders() : [];
    $header = $headers['Authorization']
        ?? $headers['authorization']
        ?? $headers['X-Auth-Token']
        ?? $headers['x-auth-token']
        ?? $_SERVER['HTTP_AUTHORIZATION']
        ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
        ?? $_SERVER['HTTP_X_AUTH_TOKEN']
        ?? '';
    if ($header !== '' && stripos($header, 'Bearer ') !== 0) {
        $header = 'Bearer ' . $header;
    }
    if (preg_match('/^Bearer\s+(.+)$/i', trim($header), $matches)) {
        return $matches[1];
    }
    return null;
}

function create_token(array $user): string
{
    $payload = [
        'sub' => (int)$user['user_id'],
        'role' => $user['role'],
        'exp' => time() + 86400
    ];
    $data = rtrim(strtr(base64_encode(json_encode($payload)), '+/', '-_'), '=');
    $signature = rtrim(strtr(base64_encode(hash_hmac('sha256', $data, TOKEN_SECRET, true)), '+/', '-_'), '=');
    return $data . '.' . $signature;
}

function require_auth(): array
{
    $token = bearer_token();
    if (!$token || substr_count($token, '.') !== 1) {
        json_response(['error' => 'Authentication required'], 401);
    }
    [$data, $signature] = explode('.', $token, 2);
    $expected = rtrim(strtr(base64_encode(hash_hmac('sha256', $data, TOKEN_SECRET, true)), '+/', '-_'), '=');
    if (!hash_equals($expected, $signature)) {
        json_response(['error' => 'Invalid token'], 401);
    }
    $payload = json_decode(base64_decode(strtr($data, '-_', '+/')), true);
    if (!$payload || (int)$payload['exp'] < time()) {
        json_response(['error' => 'Expired token'], 401);
    }
    return $payload;
}

function require_role(string $role): array
{
    $auth = require_auth();
    if ($auth['role'] !== $role) {
        json_response(['error' => 'Forbidden'], 403);
    }
    return $auth;
}
