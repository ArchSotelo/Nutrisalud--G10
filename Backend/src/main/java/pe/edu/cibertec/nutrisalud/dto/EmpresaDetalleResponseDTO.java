package pe.edu.cibertec.nutrisalud.dto;

import pe.edu.cibertec.nutrisalud.entity.Empresa;

public record EmpresaDetalleResponseDTO(Long idEmpresa, String razonSocial, String ruc, String sector,
        String direccion, String telefono, boolean estado) {

    public static EmpresaDetalleResponseDTO de(Empresa empresa) {
        return new EmpresaDetalleResponseDTO(empresa.getId(), empresa.getRazonSocial(), empresa.getRuc(),
                empresa.getSector(), empresa.getDireccion(), empresa.getTelefono(), empresa.isEstado());
    }
}
