const crypto = require('crypto');
const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const pool = require('../config/db');
const { send2FAConfirmationEmail } = require('../config/mailer');

function generateOtp() {
    return crypto.randomInt(100000, 1000000).toString();
}

async function createAndSendOtp(userRow) {
    const otpCode = generateOtp();
    await pool.query('UPDATE two_factor_otps SET used = 1 WHERE user_id = ? AND used = 0', [userRow.id]);
    await pool.query(
        'INSERT INTO two_factor_otps (user_id, otp_code, expires_at) VALUES (?, ?, DATE_ADD(NOW(), INTERVAL 10 MINUTE))',
        [userRow.id, otpCode]
    );
    await send2FAConfirmationEmail(userRow.email, userRow.name, otpCode);
}

function signToken(user) {
    return jwt.sign(
        { id: user.id, email: user.email, role: user.role },
        process.env.JWT_SECRET,
        { expiresIn: process.env.JWT_EXPIRES_IN || '7d' }
    );
}

exports.register = async (req, res, next) => {
    try {
        const { name, email, phone, password } = req.body;
        if (!name || !email || !phone || !password) {
            return res.status(400).json({ success: false, message: 'All fields are required.' });
        }
        const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
        if (!emailRegex.test(email.trim())) {
            return res.status(400).json({ success: false, message: 'Invalid email address.' });
        }
        if (password.length < 6) {
            return res.status(400).json({ success: false, message: 'Password must be at least 6 characters.' });
        }

        const [existing] = await pool.query('SELECT id FROM users WHERE email = ?', [email.trim().toLowerCase()]);
        if (existing.length > 0) {
            return res.status(409).json({ success: false, message: 'Email is already registered.' });
        }

        const hashedPassword = await bcrypt.hash(password, 10);
        const [result] = await pool.query(
            'INSERT INTO users (name, email, phone, password, role) VALUES (?, ?, ?, ?, ?)',
            [name.trim(), email.trim().toLowerCase(), phone.trim(), hashedPassword, 'user']
        );

        const user = {
            id: result.insertId,
            name: name.trim(),
            email: email.trim().toLowerCase(),
            phone: phone.trim(),
            role: 'user',
            profile_image: ''
        };
        const token = signToken(user);

        res.status(201).json({
            success: true,
            message: 'Registration successful.',
            token,
            user
        });
    } catch (err) {
        next(err);
    }
};

exports.login = async (req, res, next) => {
    try {
        const { email, password } = req.body;
        if (!email || !password) {
            return res.status(400).json({ success: false, message: 'Email and password are required.' });
        }

        const [rows] = await pool.query(
            'SELECT id, name, email, phone, password, role, profile_image FROM users WHERE email = ?',
            [email.trim().toLowerCase()]
        );
        if (rows.length === 0) {
            return res.status(401).json({ success: false, message: 'Invalid email or password.' });
        }

        const userRow = rows[0];
        const isMatch = await bcrypt.compare(password, userRow.password);
        if (!isMatch) {
            return res.status(401).json({ success: false, message: 'Invalid email or password.' });
        }

        try {
            await createAndSendOtp(userRow);
        } catch (mailErr) {
            console.error('2FA SMTP send error:', mailErr);
            return res.status(500).json({
                success: false,
                message: 'Failed to send 2FA confirmation email. Please check SMTP configuration.'
            });
        }

        res.json({
            success: true,
            requires2FA: true,
            message: 'A 6-digit confirmation code has been sent to your email.',
            email: userRow.email
        });
    } catch (err) {
        next(err);
    }
};

exports.verify2FA = async (req, res, next) => {
    try {
        const { email, otp } = req.body;
        if (!email || !otp) {
            return res.status(400).json({ success: false, message: 'Email and verification code are required.' });
        }

        const [users] = await pool.query(
            'SELECT id, name, email, phone, role, profile_image FROM users WHERE email = ?',
            [email.trim().toLowerCase()]
        );
        if (users.length === 0) {
            return res.status(404).json({ success: false, message: 'Account not found.' });
        }

        const userRow = users[0];
        const [otps] = await pool.query(
            `SELECT id FROM two_factor_otps
             WHERE user_id = ? AND otp_code = ? AND used = 0 AND expires_at > NOW()
             ORDER BY id DESC LIMIT 1`,
            [userRow.id, otp.trim()]
        );
        if (otps.length === 0) {
            return res.status(401).json({ success: false, message: 'Invalid or expired confirmation code.' });
        }

        await pool.query('UPDATE two_factor_otps SET used = 1 WHERE id = ?', [otps[0].id]);

        const user = {
            id: userRow.id,
            name: userRow.name,
            email: userRow.email,
            phone: userRow.phone,
            role: userRow.role,
            profile_image: userRow.profile_image || ''
        };
        const token = signToken(user);

        res.json({
            success: true,
            message: '2FA verified. Login successful.',
            token,
            user
        });
    } catch (err) {
        next(err);
    }
};

exports.resend2FA = async (req, res, next) => {
    try {
        const { email } = req.body;
        if (!email) {
            return res.status(400).json({ success: false, message: 'Email is required.' });
        }

        const [users] = await pool.query(
            'SELECT id, name, email FROM users WHERE email = ?',
            [email.trim().toLowerCase()]
        );
        if (users.length === 0) {
            return res.status(404).json({ success: false, message: 'Account not found.' });
        }

        await createAndSendOtp(users[0]);

        res.json({
            success: true,
            message: 'A new 6-digit confirmation code has been sent to your email.'
        });
    } catch (err) {
        next(err);
    }
};

exports.forgotPassword = async (req, res, next) => {
    try {
        const { email, phone, new_password } = req.body;
        if (!email || !phone || !new_password) {
            return res.status(400).json({
                success: false,
                message: 'Email, registered phone number, and new password are required.'
            });
        }
        if (String(new_password).length < 6) {
            return res.status(400).json({
                success: false,
                message: 'New password must be at least 6 characters.'
            });
        }

        const [rows] = await pool.query(
            'SELECT id, phone FROM users WHERE email = ?',
            [email.trim().toLowerCase()]
        );
        if (rows.length === 0) {
            return res.status(404).json({ success: false, message: 'No account found with this email.' });
        }
        if (String(rows[0].phone || '').trim() !== String(phone).trim()) {
            return res.status(400).json({ success: false, message: 'Registered phone number does not match.' });
        }

        const hashed = await bcrypt.hash(String(new_password), 10);
        await pool.query('UPDATE users SET password = ? WHERE id = ?', [hashed, rows[0].id]);

        res.json({
            success: true,
            message: 'Password reset successfully! Please login with your new password.'
        });
    } catch (err) {
        next(err);
    }
};
