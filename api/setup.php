<?php
require __DIR__ . '/config.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    json_response([
        'error' => 'Setup requires POST',
        'instruction' => 'Send POST to create the two demo accounts if they do not exist'
    ], 405);
}

$pdo = db();
$password = password_hash('Password123!', PASSWORD_DEFAULT);
$statement = $pdo->prepare(
    'INSERT IGNORE INTO users (full_name, username, password_hash, role) VALUES (?, ?, ?, ?)'
);
$statement->execute(['Staff Requester', 'staff1', $password, 'staff_requester']);
$statement->execute(['Print Operator', 'operator1', $password, 'print_operator']);

json_response([
    'message' => 'Demo accounts created if they did not already exist. Existing accounts and jobs were not changed.',
    'accounts' => [
        ['username' => 'staff1', 'password' => 'Password123!', 'role' => 'staff_requester'],
        ['username' => 'operator1', 'password' => 'Password123!', 'role' => 'print_operator']
    ]
]);
