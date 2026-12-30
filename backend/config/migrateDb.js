const pool = require('./db');

/**
 * Ensures schema upgrades (multi-category junction table and review suggestion columns)
 * are applied idempotently when the backend starts against an existing database.
 */
async function ensureSchemaUpgrades() {
    await pool.query(`
        CREATE TABLE IF NOT EXISTS recipe_categories (
            recipe_id INT NOT NULL,
            category_id INT NOT NULL,
            PRIMARY KEY (recipe_id, category_id),
            CONSTRAINT fk_rc_recipe FOREIGN KEY (recipe_id) REFERENCES recipes(id) ON DELETE CASCADE,
            CONSTRAINT fk_rc_category FOREIGN KEY (category_id) REFERENCES categories(id) ON DELETE CASCADE
        ) ENGINE=InnoDB
    `);

    await pool.query(`
        INSERT IGNORE INTO recipe_categories (recipe_id, category_id)
        SELECT id, category_id FROM recipes WHERE category_id IS NOT NULL
    `);

    const [cols] = await pool.query(`
        SELECT COLUMN_NAME
        FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'reviews'
    `);
    const existing = new Set(cols.map(c => c.COLUMN_NAME));

    if (!existing.has('suggested_time')) {
        await pool.query(`ALTER TABLE reviews ADD COLUMN suggested_time VARCHAR(100) DEFAULT '' AFTER review_text`);
    }
    if (!existing.has('suggested_ingredient')) {
        await pool.query(`ALTER TABLE reviews ADD COLUMN suggested_ingredient VARCHAR(255) DEFAULT '' AFTER suggested_time`);
    }

    await pool.query(`
        CREATE TABLE IF NOT EXISTS two_factor_otps (
            id INT AUTO_INCREMENT PRIMARY KEY,
            user_id INT NOT NULL,
            otp_code VARCHAR(10) NOT NULL,
            expires_at DATETIME NOT NULL,
            used TINYINT(1) DEFAULT 0,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            CONSTRAINT fk_otp_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
        ) ENGINE=InnoDB
    `);
}

module.exports = { ensureSchemaUpgrades };
