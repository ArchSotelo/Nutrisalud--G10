package pe.edu.cibertec.nutrisalud.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "usuario")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(nullable = false, length = 254)
    private String correo;

    @Column(length = 80)
    private String username;

    @Column(name = "contrasena_hash", nullable = false, length = 255)
    private String contrasenaHash;

    @Column(nullable = false, length = 20)
    private String rol;

    @Column(nullable = false)
    private boolean estado;

    protected Usuario() {
    }

    public Usuario(String nombres, String apellidos, String correo, String username, String contrasenaHash,
            String rol, boolean estado) {
        actualizarDatos(nombres, apellidos, correo, username);
        this.contrasenaHash = contrasenaHash;
        actualizarAcceso(rol, estado);
    }

    public void actualizarDatos(String nombres, String apellidos, String correo, String username) {
        this.nombres = nombres;
        this.apellidos = apellidos;
        this.correo = correo;
        this.username = username;
    }

    public void actualizarAcceso(String rol, boolean estado) {
        this.rol = rol;
        this.estado = estado;
    }

    public Long getId() {
        return id;
    }

    public String getNombres() {
        return nombres;
    }

    public String getApellidos() {
        return apellidos;
    }

    public String getCorreo() {
        return correo;
    }

    public String getUsername() {
        return username;
    }

    public String getContrasenaHash() {
        return contrasenaHash;
    }

    public String getRol() {
        return rol;
    }

    public boolean isEstado() {
        return estado;
    }
}
