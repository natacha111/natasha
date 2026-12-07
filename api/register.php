<?php
require __DIR__ . '/config.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    json_response(['error' => 'Method not allowed'], 405);
}

$body = json_decode(file_get_contents('php://input'), true) ?: $_POST;
$fullName = trim($body['full_name'] ?? '');
$username = trim($body['username'] ?? '');
$password = $body['password'] ?? '';

if (strlen($fullName) < 2 || !preg_match('/^[A-Za-z0-9_.-]{3,50}$/', $username) ||
    strlen($password) < 8) {
    json_response(['error' => 'Invalid registration details'], 422);
}

$check = db()->prepare('SELECT user_id FROM users WHERE username = ?');
$check->execute([$username]);
if ($check->fetch()) {
    json_response(['error' => 'Username already exists'], 409);
}

$statement = db()->prepare(
    'INSERT INTO users (full_name, username, password_hash, role) VALUES (?, ?, ?, \'staff_requester\')'
);
$statement->execute([$fullName, $username, password_hash($password, PASSWORD_DEFAULT)]);
json_response([
    'message' => 'Staff requester registered',
    'user_id' => (int)db()->lastInsertId()
], 201);
