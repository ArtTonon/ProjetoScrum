package br.edu.ifsp.scrum.dao;

import java.sql.*;

public final class Conexao {
    private static final String URL = "jdbc:sqlite:scrum.db";
    private Conexao() {}

    public static Connection conectar() throws SQLException {
        Connection conexao = DriverManager.getConnection(URL);
        try (Statement stmt = conexao.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException e) {
            conexao.close();
            throw e;
        }
        return conexao;
    }

    public static void inicializar() throws SQLException {
        try (Connection c = conectar(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS usuarios (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nome TEXT NOT NULL,
                    email TEXT NOT NULL UNIQUE,
                    senha TEXT NOT NULL,
                    cargo TEXT NOT NULL
                )
                """);
            // Em bancos antigos com emails duplicados ignorando maiusculas, a criacao falha.
            // Nao removemos nenhum registro automaticamente.
            s.execute("CREATE UNIQUE INDEX IF NOT EXISTS idx_email_unico ON usuarios(email COLLATE NOCASE)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS itens_backlog (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    titulo TEXT NOT NULL,
                    descricao TEXT,
                    prioridade INTEGER NOT NULL,
                    status TEXT NOT NULL DEFAULT 'PENDENTE'
                )
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS sprints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    nome TEXT NOT NULL,
                    objetivo TEXT,
                    data_inicio TEXT NOT NULL,
                    data_fim TEXT NOT NULL,
                    status TEXT NOT NULL DEFAULT 'PLANEJADA'
                )
                """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS tarefas (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    titulo TEXT NOT NULL,
                    descricao TEXT,
                    status TEXT NOT NULL DEFAULT 'A FAZER',
                    estimativa_horas REAL NOT NULL,
                    usuario_id INTEGER,
                    sprint_id INTEGER NOT NULL,
                    backlog_id INTEGER,
                    FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE SET NULL,
                    FOREIGN KEY (sprint_id) REFERENCES sprints(id),
                    FOREIGN KEY (backlog_id) REFERENCES itens_backlog(id)
                )
                """);
            String calculo = """
                UPDATE itens_backlog SET status=CASE
                  WHEN NOT EXISTS(SELECT 1 FROM tarefas WHERE backlog_id=itens_backlog.id) THEN 'PENDENTE'
                  WHEN NOT EXISTS(SELECT 1 FROM tarefas WHERE backlog_id=itens_backlog.id AND UPPER(status) NOT IN ('CONCLUÍDA','CONCLUIDA')) THEN 'EM VALIDAÇÃO'
                  WHEN EXISTS(SELECT 1 FROM tarefas WHERE backlog_id=itens_backlog.id AND UPPER(status)<>'A FAZER') THEN 'EM ANDAMENTO'
                  ELSE 'PLANEJADO' END
                """;
            s.execute("CREATE TRIGGER IF NOT EXISTS backlog_tarefa_insert AFTER INSERT ON tarefas BEGIN " + calculo + " WHERE id=NEW.backlog_id; END");
            s.execute("CREATE TRIGGER IF NOT EXISTS backlog_tarefa_update AFTER UPDATE OF status ON tarefas WHEN OLD.status<>NEW.status BEGIN " + calculo + " WHERE id=NEW.backlog_id; END");
            s.execute("CREATE TRIGGER IF NOT EXISTS backlog_tarefa_delete AFTER DELETE ON tarefas BEGIN " + calculo + " WHERE id=OLD.backlog_id; END");
            s.execute("CREATE TABLE IF NOT EXISTS migracoes_backlog (id INTEGER PRIMARY KEY)");
            s.execute("BEGIN");
            try {
                s.execute(calculo + " WHERE status NOT IN ('CONCLUÍDO','CONCLUIDO') AND NOT EXISTS(SELECT 1 FROM migracoes_backlog WHERE id=1)");
                s.execute("INSERT OR IGNORE INTO migracoes_backlog VALUES(1)");
                s.execute("COMMIT");
            } catch(SQLException e) { s.execute("ROLLBACK"); throw e; }
        }
    }
}
