package com.mycompany.krono;

/**
 * Clase principal del .jar ejecutable (maven-shade-plugin).
 *
 * Al ejecutar un fat-jar en el classpath, si la clase Main extiende Application la JVM aborta con
 * "faltan los componentes de JavaFX runtime". Este lanzador intermedio, que no extiende
 * Application, evita ese problema.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        // Prueba manual del correo semanal, sin abrir la ventana: Krono.exe --enviar-resumen
        if (java.util.Arrays.asList(args).contains("--enviar-resumen")) {
            try {
                new com.mycompany.krono.service.ResumenSemanalService().enviarAhora();
                System.out.println("[Krono] Resumen semanal enviado.");
                System.exit(0);
            } catch (Exception e) {
                System.err.println("[Krono] No se pudo enviar el resumen: " + e);
                System.exit(1);
            }
        }
        App.main(args);
    }
}
