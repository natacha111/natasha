<?php
require __DIR__ . '/config.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    json_response(['error' => 'Method not allowed'], 405);
}

$rawBody = file_get_contents('php://input');
$body = json_decode($rawBody, true);
if (!is_array($body)) {
    $body = $_POST;
}
$username = trim($body['username'] ?? '');
$password = $body['password'] ?? '';

try {
    $pdo = db();
    $statement = $pdo->prepare(
        'SELECT user_id, full_name, username, password_hash, role FROM users WHERE username = ?'
    );
    $statement->execute([$username]);
    $user = $statement->fetch();
} catch (Throwable $error) {
    json_response([
        'error' => 'Database connection failed',
        'detail' => 'Check DB_HOST, DB_NAME, DB_USER and DB_PASS in api/config.php, then confirm the tables exist.'
    ], 500);
}

if (!$user || !password_verify($password, $user['password_hash'])) {
    json_response([
        'error' => 'Invalid username or password',
        'username_received' => $username,
        'password_length_received' => strlen($password)
    ], 401);
}

$token = create_token($user);
json_response([
    'token' => $token,
    'user' => [
        'user_id' => (int)$user['user_id'],
        'full_name' => $user['full_name'],
        'username' => $user['username'],
        'role' => $user['role']
    ]
]);
