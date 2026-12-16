package com.sbertech.app.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "listening_progress")
@Getter
@Setter
public class ListeningProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private AudioContent material;

    @Column(name = "source_version", nullable = false)
    private Integer sourceVersion;

    @Column(name = "position_ms", nullable = false)
    private long positionMs;

    @Column(name = "last_listened_at", nullable = false)
    private Instant lastListenedAt;
}
