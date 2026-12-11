package com.payplate.authentication.dto;

public class VerifyAnswerResponseDto {

    private boolean verified;
    private String resetToken;

    public VerifyAnswerResponseDto(boolean verified, String resetToken) {
        this.verified = verified;
        this.resetToken = resetToken;
    }

    public boolean isVerified() {
        return verified;
    }

    public void setVerified(boolean verified) {
        this.verified = verified;
    }

    public String getResetToken() {
        return resetToken;
    }

    public void setResetToken(String resetToken) {
        this.resetToken = resetToken;
    }
}
