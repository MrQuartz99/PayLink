package com.paylink.catalog.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * Persistence layer JPA entity mapping {@code catalog.service_input_field}. Kept internal to {@code
 * catalog.persistence}.
 */
@Entity
@Table(schema = "catalog", name = "service_input_field")
public class InputFieldEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private BillerServiceEntity service;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "label", nullable = false, length = 100)
    private String label;

    @Column(name = "pattern", length = 200)
    private String pattern;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "position", nullable = false)
    private int position;

    protected InputFieldEntity() {}

    /** New input field row; {@code position} is the admin-supplied list index + 1 (plan F9). */
    public InputFieldEntity(
            UUID id,
            BillerServiceEntity service,
            String name,
            String label,
            String pattern,
            boolean required,
            int position) {
        this.id = id;
        this.service = service;
        this.name = name;
        this.label = label;
        this.pattern = pattern;
        this.required = required;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getLabel() {
        return label;
    }

    public String getPattern() {
        return pattern;
    }

    public boolean isRequired() {
        return required;
    }

    public int getPosition() {
        return position;
    }
}
