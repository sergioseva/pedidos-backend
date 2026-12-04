package com.librosmario.pedidos.entity.user;

/**
 * Created by rajeevkumarsingh on 07/12/17.
 */
public enum  RoleName {
    ROLE_USER,
    ROLE_ADMIN,
    /** Ve y usa el menu de Contabilidad (Caja, Gastos, Socios, Facturas, Cierre de Caja, Resultado
     *  del Mes) sin ser admin -- pensado para un contador externo que no debe poder, por ejemplo,
     *  gestionar usuarios ni el resto de Configuracion. */
    ROLE_CONTABLE
}
