CREATE TABLE IF NOT EXISTS users (
    user_id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('staff_requester', 'print_operator') NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS print_requests (
    request_id INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    requester_id INT UNSIGNED NOT NULL,
    document_title VARCHAR(255) NOT NULL,
    page_count INT UNSIGNED NOT NULL,
    copies INT UNSIGNED NOT NULL,
    print_mode ENUM('black_and_white', 'colour') NOT NULL,
    file_path VARCHAR(255) NOT NULL,
    status ENUM('pending', 'in_progress', 'ready', 'cancelled') NOT NULL DEFAULT 'pending',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at DATETIME NULL DEFAULT NULL,
    CONSTRAINT fk_request_user
        FOREIGN KEY (requester_id) REFERENCES users(user_id)
        ON UPDATE CASCADE
        ON DELETE RESTRICT,
    INDEX idx_request_status (status),
    INDEX idx_request_requester (requester_id)
) ENGINE=InnoDB;

-- Run api/setup.php once after importing this file to create exactly:
-- staff1 / Password123! (staff_requester)
-- operator1 / Password123! (print_operator)
