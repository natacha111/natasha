<?php
require __DIR__ . '/config.php';

$method = $_SERVER['REQUEST_METHOD'];

// Shared hosts may strip Authorization and custom headers. Multipart PDF
// submissions also carry the token in a regular form field for this case.
if ($method === 'POST' && !empty($_POST['api_token']) && is_string($_POST['api_token'])) {
    $_SERVER['HTTP_AUTHORIZATION'] = 'Bearer ' . $_POST['api_token'];
}

$auth = require_auth();

if ($method === 'GET') {
    $status = trim($_GET['status'] ?? '');
    $history = isset($_GET['history']) && $_GET['history'] === '1';

    if (isset($_GET['file'])) {
        $requestId = filter_var($_GET['file'], FILTER_VALIDATE_INT);
        if (!$requestId || $requestId < 1) {
            json_response(['error' => 'Invalid request ID'], 422);
        }

        $fileStatement = db()->prepare(
            'SELECT requester_id, file_path FROM print_requests WHERE request_id = ?'
        );
        $fileStatement->execute([$requestId]);
        $fileRequest = $fileStatement->fetch();
        if (!$fileRequest ||
            ($auth['role'] !== 'print_operator' &&
                ((int)$auth['sub'] !== (int)$fileRequest['requester_id'] ||
                    $auth['role'] !== 'staff_requester'))) {
            json_response(['error' => 'File not found'], 404);
        }

        $storedName = basename($fileRequest['file_path']);
        if (!preg_match('/^[a-f0-9]{32}\.pdf$/', $storedName)) {
            json_response(['error' => 'Invalid stored file path'], 500);
        }
        $fileOnDisk = __DIR__ . '/../uploads/' . $storedName;
        if (!is_file($fileOnDisk) || !is_readable($fileOnDisk)) {
            json_response(['error' => 'PDF file is missing from the server'], 404);
        }

        header('Content-Type: application/pdf');
        header('Content-Length: ' . filesize($fileOnDisk));
        header('Content-Disposition: attachment; filename="print-job-' . (int)$requestId . '.pdf"');
        header('X-Content-Type-Options: nosniff');
        readfile($fileOnDisk);
        exit;
    }

    $sql = 'SELECT r.request_id, r.requester_id, u.full_name AS requester_name,
                   r.document_title, r.page_count, r.copies, r.print_mode,
                   r.file_path, r.status, r.created_at, r.deleted_at
            FROM print_requests r
            JOIN users u ON u.user_id = r.requester_id';
    $params = [];

    if ($auth['role'] === 'staff_requester') {
        $sql .= ' WHERE r.requester_id = ?';
        $params[] = (int)$auth['sub'];
    } else {
        $sql .= ' WHERE 1=1';
    }

    if ($history) {
        $sql .= ' AND r.deleted_at IS NOT NULL';
    } elseif ($status !== '') {
        $sql .= ' AND r.status = ?';
        $params[] = $status;
    } else {
        $sql .= ' AND r.deleted_at IS NULL';
    }

    $sql .= ' ORDER BY r.created_at DESC';
    $statement = db()->prepare($sql);
    $statement->execute($params);
    json_response(['requests' => $statement->fetchAll()]);
}

if ($method === 'POST') {
    require_role('staff_requester');
    $title = trim($_POST['document_title'] ?? '');
    $pageCount = filter_input(INPUT_POST, 'page_count', FILTER_VALIDATE_INT);
    $copies = filter_input(INPUT_POST, 'copies', FILTER_VALIDATE_INT);
    $printMode = trim($_POST['print_mode'] ?? '');

    if ($title === '' || !$pageCount || $pageCount < 1 ||
        !$copies || $copies < 1 || !in_array($printMode, ['black_and_white', 'colour'], true)) {
        json_response(['error' => 'Invalid job details'], 422);
    }
    if (!isset($_FILES['pdf']) || $_FILES['pdf']['error'] !== UPLOAD_ERR_OK) {
        json_response(['error' => 'A PDF file is required'], 422);
    }

    $file = $_FILES['pdf'];
    $finfo = new finfo(FILEINFO_MIME_TYPE);
    $mime = $finfo->file($file['tmp_name']);
    $extension = strtolower(pathinfo($file['name'], PATHINFO_EXTENSION));
    if ($mime !== 'application/pdf' || $extension !== 'pdf') {
        json_response(['error' => 'Only PDF files are accepted'], 422);
    }
    if ($file['size'] > 20 * 1024 * 1024) {
        json_response(['error' => 'PDF must be 20 MB or smaller'], 422);
    }

    $uploadDir = __DIR__ . '/../uploads';
    if (!is_dir($uploadDir)) mkdir($uploadDir, 0755, true);
    $storedName = bin2hex(random_bytes(16)) . '.pdf';
    if (!move_uploaded_file($file['tmp_name'], $uploadDir . '/' . $storedName)) {
        json_response(['error' => 'Could not store PDF'], 500);
    }

    $relativePath = 'uploads/' . $storedName;
    $statement = db()->prepare(
        'INSERT INTO print_requests
         (requester_id, document_title, page_count, copies, print_mode, file_path)
         VALUES (?, ?, ?, ?, ?, ?)'
    );
    $statement->execute([(int)$auth['sub'], $title, $pageCount, $copies, $printMode, $relativePath]);
    json_response(['message' => 'Print job submitted', 'request_id' => (int)db()->lastInsertId()], 201);
}

if ($method === 'PUT') {
    $body = json_decode(file_get_contents('php://input'), true) ?: [];
    $requestId = (int)($body['request_id'] ?? 0);
    $status = $body['status'] ?? '';

    $statement = db()->prepare('SELECT requester_id, status, deleted_at FROM print_requests WHERE request_id = ?');
    $statement->execute([$requestId]);
    $request = $statement->fetch();
    if (!$request || $request['deleted_at'] !== null) {
        json_response(['error' => 'Request not found'], 404);
    }

    if (isset($body['cancel'])) {
        if ($auth['role'] !== 'staff_requester' || (int)$auth['sub'] !== (int)$request['requester_id']) {
            json_response(['error' => 'Forbidden'], 403);
        }
        if ($request['status'] !== 'pending') {
            json_response(['error' => 'Only pending jobs can be cancelled'], 422);
        }
        $update = db()->prepare(
            'UPDATE print_requests SET deleted_at = NOW(), status = \'cancelled\' WHERE request_id = ?'
        );
        $update->execute([$requestId]);
        json_response(['message' => 'Request cancelled']);
    }

    if (isset($body['edit'])) {
        if ($auth['role'] !== 'staff_requester' ||
            (int)$auth['sub'] !== (int)$request['requester_id'] ||
            $request['status'] !== 'pending') {
            json_response(['error' => 'Only an owner can edit a pending job'], 403);
        }
        $title = trim($body['document_title'] ?? '');
        $pageCount = (int)($body['page_count'] ?? 0);
        $copies = (int)($body['copies'] ?? 0);
        $printMode = $body['print_mode'] ?? '';
        if ($title === '' || $pageCount < 1 || $copies < 1 ||
            !in_array($printMode, ['black_and_white', 'colour'], true)) {
            json_response(['error' => 'Invalid job details'], 422);
        }
        $update = db()->prepare(
            'UPDATE print_requests
             SET document_title = ?, page_count = ?, copies = ?, print_mode = ?
             WHERE request_id = ?'
        );
        $update->execute([$title, $pageCount, $copies, $printMode, $requestId]);
        json_response(['message' => 'Request updated']);
    }

    require_role('print_operator');
    if (!in_array($status, ['in_progress', 'ready'], true)) {
        json_response(['error' => 'Invalid status'], 422);
    }
    $allowed = ($request['status'] === 'pending' && $status === 'in_progress')
        || ($request['status'] === 'in_progress' && $status === 'ready');
    if (!$allowed) {
        json_response(['error' => 'Invalid status transition'], 422);
    }
    $update = db()->prepare('UPDATE print_requests SET status = ? WHERE request_id = ?');
    $update->execute([$status, $requestId]);
    json_response(['message' => 'Status updated']);
}

json_response(['error' => 'Method not allowed'], 405);
