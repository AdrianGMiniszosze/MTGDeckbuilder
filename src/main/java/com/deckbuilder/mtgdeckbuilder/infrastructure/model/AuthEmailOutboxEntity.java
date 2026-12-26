package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import com.deckbuilder.mtgdeckbuilder.model.AccountActionPurpose;
import com.deckbuilder.mtgdeckbuilder.model.AuthEmailMessageType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(name = "auth_email_outbox")
@Data
@NoArgsConstructor
public class AuthEmailOutboxEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(name = "message_type", nullable = false, length = 32)
	private AuthEmailMessageType messageType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 32)
	private AccountActionPurpose purpose;

	@Column(length = 320)
	@ToString.Exclude
	private String recipient;

	@Column(name = "encrypted_token", columnDefinition = "bytea")
	@ToString.Exclude
	private byte[] encryptedToken;

	@Column(name = "token_expires_at")
	private LocalDateTime tokenExpiresAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private AuthEmailOutboxStatus status;

	@Column(name = "attempt_count", nullable = false)
	private int attemptCount;

	@Column(name = "next_attempt_at", nullable = false)
	private LocalDateTime nextAttemptAt;

	@Column(name = "locked_until")
	private LocalDateTime lockedUntil;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;
}
