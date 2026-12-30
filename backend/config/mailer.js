const nodemailer = require('nodemailer');

function isSmtpConfigured() {
    const user = (process.env.SMTP_USER || '').trim();
    const pass = (process.env.SMTP_PASS || '').replace(/\s+/g, '').trim();
    return (
        user.length > 0 &&
        pass.length > 0 &&
        !user.startsWith('your_') &&
        !pass.startsWith('your_')
    );
}

async function createTransporter() {
    if (isSmtpConfigured()) {
        const port = Number(process.env.SMTP_PORT || 587);
        const secure = process.env.SMTP_SECURE === 'true' || port === 465;
        return {
            transporter: nodemailer.createTransport({
                host: process.env.SMTP_HOST || 'smtp.gmail.com',
                port,
                secure,
                auth: {
                    user: process.env.SMTP_USER.trim(),
                    pass: process.env.SMTP_PASS.replace(/\s+/g, '').trim()
                }
            }),
            isTestAccount: false
        };
    }

    // Fallback to Ethereal test SMTP when real SMTP credentials are not yet configured in .env
    const testAccount = await nodemailer.createTestAccount();
    return {
        transporter: nodemailer.createTransport({
            host: testAccount.smtp.host,
            port: testAccount.smtp.port,
            secure: testAccount.smtp.secure,
            auth: {
                user: testAccount.user,
                pass: testAccount.pass
            }
        }),
        isTestAccount: true
    };
}

/**
 * Sends a 2-Factor Authentication confirmation/OTP email via SMTP.
 * @param {string} toEmail
 * @param {string} userName
 * @param {string} otpCode
 */
async function send2FAConfirmationEmail(toEmail, userName, otpCode) {
    const from = process.env.SMTP_FROM || process.env.SMTP_USER || 'SmartRecipe <no-reply@smartrecipe.com>';
    const displayName = userName || 'Chef';

    const subject = 'SmartRecipe - Your 2-Factor Authentication Code';
    const text =
        `Hello ${displayName},\n\n` +
        `Your SmartRecipe 2-Factor Authentication (2FA) confirmation code is: ${otpCode}\n\n` +
        `This code will expire in 10 minutes.\n` +
        `If you did not attempt to sign in, please ignore this email.\n\n` +
        `- SmartRecipe Team`;

    const html = `
        <div style="font-family: Arial, sans-serif; max-width: 520px; margin: 0 auto; padding: 24px; border: 1px solid #eeeeee; border-radius: 12px;">
            <h2 style="color: #FF6B35; margin-top: 0;">SmartRecipe 2FA Verification</h2>
            <p>Hello <strong>${displayName}</strong>,</p>
            <p>Use the confirmation code below to complete your sign-in:</p>
            <div style="background: #FFF4EF; border: 1px dashed #FF6B35; border-radius: 8px; padding: 16px; text-align: center; margin: 20px 0;">
                <span style="font-size: 28px; font-weight: bold; letter-spacing: 6px; color: #222222;">${otpCode}</span>
            </div>
            <p style="color: #555555; font-size: 14px;">This code is valid for <strong>10 minutes</strong>. Do not share it with anyone.</p>
            <hr style="border: none; border-top: 1px solid #eeeeee; margin: 20px 0;" />
            <p style="color: #888888; font-size: 12px; margin-bottom: 0;">If you did not try to log in to SmartRecipe, you can safely ignore this email.</p>
        </div>
    `;

    const { transporter, isTestAccount } = await createTransporter();
    const info = await transporter.sendMail({
        from,
        to: toEmail,
        subject,
        text,
        html
    });

    if (isTestAccount) {
        console.log(`[2FA SMTP Test Mode] OTP for ${toEmail}: ${otpCode}`);
        console.log(`[2FA SMTP Preview URL] ${nodemailer.getTestMessageUrl(info)}`);
    } else {
        console.log(`[2FA SMTP] Confirmation email sent to ${toEmail} (messageId: ${info.messageId})`);
    }

    return {
        messageId: info.messageId,
        previewUrl: isTestAccount ? nodemailer.getTestMessageUrl(info) : null,
        isTestAccount
    };
}

module.exports = {
    send2FAConfirmationEmail,
    isSmtpConfigured
};
