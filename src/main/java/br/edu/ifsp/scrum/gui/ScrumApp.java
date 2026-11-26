package br.edu.ifsp.scrum.gui;

import br.edu.ifsp.scrum.dao.*;
import br.edu.ifsp.scrum.model.Usuario;
import br.edu.ifsp.scrum.service.PlanejamentoService;
import javafx.application.Application;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Interface JavaFX; o menu de terminal permanece em br.edu.ifsp.scrum.Main. */
public class ScrumApp extends Application {
    private final UsuarioDAO usuarios = new UsuarioDAO();
    private final ProductBacklogDAO backlog = new ProductBacklogDAO();
    private final SprintDAO sprints = new SprintDAO();
    private final TarefaDAO tarefas = new TarefaDAO();
    private final PlanejamentoService planejamento = new PlanejamentoService();
    private Stage janela;
    private Usuario sessao;
    private BorderPane base;
    private VBox conteudo;

    @Override public void start(Stage stage) {
        janela = stage;
        janela.setTitle("Scrum Manager | IFSP");
        janela.setMinWidth(900);
        janela.setMinHeight(650);
        try {
            Conexao.inicializar();
            usuarios.migrarSenhasAntigas();
            if (usuarios.contarUsuarios() < 0) 
                throw new SQLException("Falha ao consultar usuarios");
            if (usuarios.contarUsuarios() == 0) 
                mostrarPrimeiroAcesso();
            else mostrarLogin();
        } catch (SQLException e) { 
            erro("Falha ao iniciar o banco: " + e.getMessage()); 
        }
        stage.show();
    }

    private void tela(Parent root) {
        Scene scene = new Scene(root, 1100, 720);
        var css = getClass().getResource("/css/app.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        janela.setScene(scene);
    }

    private void mostrarPrimeiroAcesso() {
        TextField nome = texto("Nome do Product Owner");
        TextField email = texto("E-mail");
        PasswordField senha = senha("Senha inicial");
        Button criar = primario("Criar conta inicial");
        criar.setOnAction(e -> {
            if (nome.getText().isBlank() || email.getText().isBlank() || senha.getText().isBlank()) { 
                aviso("Preencha todos os campos."); return; 
            }
            if (usuarios.salvar(new Usuario(0, nome.getText().trim(), email.getText().trim(), senha.getText(), "Product Owner"))) {
                aviso("Conta inicial criada. Entre com seu e-mail e senha.");
                mostrarLogin();
            } else aviso("Nao foi possivel cadastrar. Confira o e-mail.");
        });
        tela(centralizar("Primeiro acesso", "Cadastre o Product Owner que administrara o projeto.", nome, email, senha, criar));
    }

    private void mostrarLogin() {
        sessao = null;
        TextField email = texto("E-mail");
        PasswordField senha = senha("Senha");
        Label feedback = new Label();
        feedback.getStyleClass().add("error-label");
        Button entrar = primario("Entrar no sistema");
        entrar.setDefaultButton(true);
        entrar.setOnAction(e -> {
            Usuario u = usuarios.autenticar(email.getText(), senha.getText());
            senha.clear();
            if (u == null) { feedback.setText("E-mail ou senha incorretos."); return; }
            sessao = u;
            mostrarPainel("Dashboard");
        });
        tela(centralizar("Scrum Manager", "Acesse seu ambiente de gerenciamento Scrum.", email, senha, feedback, entrar));
    }

    private Parent centralizar(String titulo, String subtitulo, Node... campos) {
        VBox caixa = new VBox(14);
        caixa.getStyleClass().add("auth-card");
        caixa.setMaxWidth(430);
        Label t = new Label(titulo); 
        t.getStyleClass().add("auth-title");
        Label s = new Label(subtitulo); 
        s.getStyleClass().add("subtitle"); 
        s.setWrapText(true);
        caixa.getChildren().addAll(t,s);
        caixa.getChildren().addAll(campos);
        StackPane root = new StackPane(caixa);
        root.getStyleClass().add("auth-bg");
        return root;
    }

    private boolean permitido(String tela) {
        if (sessao == null) return false;
        String cargo = sessao.getCargo();
        boolean po = "Product Owner".equals(cargo);
        boolean sm = "Scrum Master".equals(cargo);
        boolean dev = "Desenvolvedor".equals(cargo);
        if (!po && !sm && !dev) return false;
        return switch (tela) {
            case "Alterar status do Backlog", "Alterar prioridade", "Cadastrar usuario", "Alterar cargo", "Excluir usuario", "Novo item" -> po;
            case "Nova Sprint", "Encerrar Sprint" -> po || sm;
            case "Usuarios", "Planejar Sprint", "Dashboard", "Backlog", "Sprints", "Tarefas", "Atualizar tarefa" -> true;
            default -> false;
        };
    }

    private void mostrarPainel(String pagina) {
        if (!permitido(pagina)) { 
            aviso("Acesso nao permitido para seu cargo."); 
            return; 
        }
        base = new BorderPane(); 
        base.getStyleClass().add("app-root");
        VBox menu = new VBox(9); 
        menu.getStyleClass().add("sidebar"); 
        menu.setPrefWidth(230);
        Label marca = new Label("SCRUM MANAGER"); 
        marca.getStyleClass().add("brand");
        Label usuario = new Label(sessao.getNome()); 
        usuario.getStyleClass().add("user-name");
        Label cargo = new Label(sessao.getCargo()); 
        cargo.getStyleClass().add("user-role");
        menu.getChildren().addAll(marca, usuario, cargo, new Separator());
        for (String item : List.of("Dashboard", "Backlog", "Sprints", "Tarefas", "Usuarios")) {
            if (!permitido(item)) continue;
            Button b = new Button(item); 
            b.getStyleClass().add("nav-button");
            if (item.equals(pagina)) b.getStyleClass().add("nav-active");
            b.setMaxWidth(Double.MAX_VALUE); 
            b.setOnAction(e -> mostrarPainel(item));
            menu.getChildren().add(b);
        }
        Region espaco = new Region(); 
        VBox.setVgrow(espaco, Priority.ALWAYS);
        Button sair = new Button("Trocar usuario / Sair"); 
        sair.getStyleClass().add("nav-button");
        sair.setMaxWidth(Double.MAX_VALUE); 
        sair.setOnAction(e -> mostrarLogin());
        menu.getChildren().addAll(espaco, sair);
        base.setLeft(menu);
        conteudo = new VBox(18); 
        conteudo.getStyleClass().add("content");
        ScrollPane scroll = new ScrollPane(conteudo); 
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("content-scroll"); 
        base.setCenter(scroll);
        tela(base);
        switch (pagina) {
            case "Dashboard" -> dashboard();
            case "Backlog" -> paginaBacklog();
            case "Sprints" -> paginaSprints();
            case "Tarefas" -> paginaTarefas();
            case "Usuarios" -> paginaUsuarios();
        }
    }

    private void cabecalho(String titulo, String descricao) {
        Label t = new Label(titulo); 
        t.getStyleClass().add("page-title");
        Label d = new Label(descricao); 
        d.getStyleClass().add("subtitle");
        conteudo.getChildren().addAll(t,d);
    }

    private List<String[]> consultar(String sql) {
        List<String[]> linhas = new ArrayList<>();
        try (Connection c = Conexao.conectar(); 
        PreparedStatement p = c.prepareStatement(sql);
            ResultSet r = p.executeQuery()) {
                int n = r.getMetaData().getColumnCount();
                while (r.next()) {
                    String[] linha = new String[n];
                    for (int i=0;i<n;i++) linha[i] = r.getString(i+1);
                    linhas.add(linha);
                }
            } catch (SQLException e) { 
                erro("Erro ao consultar dados: " + e.getMessage()); 
            }
        return linhas;
    }

    private TableView<String[]> tabela(String[] colunas, List<String[]> linhas) {
        TableView<String[]> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        for (int i=0;i<colunas.length;i++) {
            final int indice=i;
            TableColumn<String[],String> coluna = new TableColumn<>(colunas[i]);
            coluna.setCellValueFactory(v -> new javafx.beans.property.SimpleStringProperty(
                v.getValue()[indice] == null ? "-" : v.getValue()[indice]));
            table.getColumns().add(coluna);
        }
        table.getItems().addAll(linhas);
        table.setPlaceholder(new Label("Nenhum registro encontrado."));
        table.setPrefHeight(370);
        return table;
    }

    private void dashboard() {
        cabecalho("Visao geral", "Acompanhe as informacoes do projeto em tempo real.");
        List<String[]> contagens = consultar("SELECT (SELECT COUNT(*) FROM usuarios), (SELECT COUNT(*) FROM itens_backlog), (SELECT COUNT(*) FROM sprints), (SELECT COUNT(*) FROM tarefas), (SELECT COUNT(*) FROM tarefas WHERE status='Concluída')");
        String[] valores = contagens.isEmpty() ? new String[]{"0","0","0","0","0"} : contagens.get(0);
        HBox cards = new HBox(12);
        String[] rotulos={"Membros", "Itens do backlog", "Sprints", "Tarefas", "Concluidas"};
        for(int i=0;i<rotulos.length;i++) {
            VBox card = new VBox(9); 
            card.getStyleClass().add("metric-card");
            Label valor = new Label(valores[i]); 
            valor.getStyleClass().add("metric-value");
            Label nome = new Label(rotulos[i]); 
            nome.getStyleClass().add("subtitle");
            card.getChildren().addAll(nome,valor); 
            HBox.setHgrow(card,Priority.ALWAYS);
            cards.getChildren().add(card);
        }
        conteudo.getChildren().add(cards);
        Label recente = new Label("Ultimas tarefas"); 
        recente.getStyleClass().add("section-title");
        conteudo.getChildren().addAll(recente, tabela(new String[]{"ID","Tarefa","Status","Sprint"},
            consultar("SELECT t.id,t.titulo,t.status,s.nome FROM tarefas t JOIN sprints s ON s.id=t.sprint_id ORDER BY t.id DESC LIMIT 10")));
    }

    
    private void paginaBacklog() {
        cabecalho("Product Backlog", "Itens ordenados por prioridade.");

        if (permitido("Novo item")) {
            HBox botoes = new HBox(10);
            Button novo = primario("+ Adicionar item");
            novo.setOnAction(e -> novoItem());
            Button prioridade = primario("Alterar prioridade");
            prioridade.setOnAction(e -> {
                ComboBox<String[]> escolha = combo(consultar(
                    "SELECT id,titulo FROM itens_backlog ORDER BY prioridade,id"
                ));
                TextField valor = texto("Nova prioridade");

                formulario("Alterar prioridade", () -> {
                    if (escolha.getValue() == null ||
                        !backlog.alterarPrioridade(
                            Integer.parseInt(escolha.getValue()[0]),
                            Integer.parseInt(valor.getText().trim()),
                            sessao))
                        throw new IllegalArgumentException("Alteracao recusada.");
                    mostrarPainel("Backlog");
                }, escolha, valor);
            });

            Button alterar = primario("Alterar status");
            alterar.setOnAction(e -> {
                if (!permitido("Alterar status do Backlog")) return;
                ComboBox<String[]> escolha = combo(consultar("SELECT id,titulo,status FROM itens_backlog ORDER BY prioridade,id"));
                ComboBox<String> novoStatus = new ComboBox<>();
                novoStatus.getItems().addAll(ProductBacklogDAO.STATUS);
                novoStatus.setPromptText("Novo status");

                formulario("Alterar status do Backlog", () -> {
                    if (escolha.getValue() == null ||
                        novoStatus.getValue() == null ||
                        !backlog.alterarStatus(
                            Integer.parseInt(escolha.getValue()[0]),
                            novoStatus.getValue(),
                            sessao))
                        throw new IllegalArgumentException(
                            "Alteracao recusada. Para concluir, todas as tarefas devem estar prontas."
                        );
                    mostrarPainel("Backlog");
                }, escolha, novoStatus);
            });

            botoes.getChildren().addAll(novo, prioridade, alterar);

            conteudo.getChildren().add(botoes);
        }
        conteudo.getChildren().add(tabela(
            new String[]{"ID", "Titulo", "Descricao", "Prioridade", "Status"},
            consultar("SELECT id,titulo,descricao,prioridade,status FROM itens_backlog ORDER BY prioridade,id")
        ));
    }

    private void novoItem() {
        if (!permitido("Novo item")) return;
        TextField titulo=texto("Titulo"), descricao=texto("Descricao"), prioridade=texto("Prioridade (1 = maior)");
        formulario("Novo item do Backlog", () -> {
            int p = Integer.parseInt(prioridade.getText().trim());
            if(titulo.getText().isBlank() || p<1) throw new IllegalArgumentException("Informe titulo e prioridade valida.");
            if(backlog.salvar(titulo.getText().trim(),descricao.getText().trim(),p)<1) throw new IllegalArgumentException("Falha ao salvar item.");
            mostrarPainel("Backlog");
        }, titulo,descricao,prioridade);
    }

    private void paginaSprints() {
        cabecalho("Sprints", "Planejamento e acompanhamento das iteracoes.");
        {
            HBox botoes=new HBox(10);
            Button nova=primario("+ Criar Sprint"); 
            nova.setOnAction(e -> novaSprint());
            Button planejar=primario("Planejar tarefa"); 
            planejar.setOnAction(e -> planejarTarefa());
            if(permitido("Nova Sprint")) botoes.getChildren().add(nova);
            botoes.getChildren().add(planejar);
            if(permitido("Encerrar Sprint")) { 
                Button encerrar=primario("Encerrar Sprint"); 
                encerrar.setOnAction(e -> { ComboBox<String[]> escolha=combo(consultar("SELECT id,nome FROM sprints WHERE status<>'ENCERRADA'")); 
                formulario("Encerrar Sprint", () -> { 
                    if(escolha.getValue()==null || !sprints.encerrar(Integer.parseInt(escolha.getValue()[0]),sessao)) throw new IllegalArgumentException("Alteracao recusada."); 
                    mostrarPainel("Sprints"); 
                },escolha); }); 
                botoes.getChildren().add(encerrar); 
            } conteudo.getChildren().add(botoes);
        }
        conteudo.getChildren().add(tabela(new String[]{"ID","Nome","Objetivo","Inicio","Fim","Status"},
            consultar("SELECT id,nome,objetivo,data_inicio,data_fim,status FROM sprints ORDER BY id DESC")));
    }

    private void novaSprint() {
        if (!permitido("Nova Sprint")) return;
        TextField nome=texto("Nome"), objetivo=texto("Objetivo");
        DatePicker inicio=new DatePicker(LocalDate.now()), 
        fim=new DatePicker(LocalDate.now().plusDays(14));
        inicio.setPromptText("Inicio"); 
        fim.setPromptText("Fim");
        formulario("Criar Sprint", () -> {
            if(nome.getText().isBlank() || inicio.getValue()==null || fim.getValue()==null || fim.getValue().isBefore(inicio.getValue()))
                throw new IllegalArgumentException("Confira o nome e as datas.");
            if(sprints.salvar(nome.getText().trim(),objetivo.getText().trim(),inicio.getValue(),fim.getValue())<1)
                throw new IllegalArgumentException("Falha ao salvar Sprint.");
            mostrarPainel("Sprints");
        },nome,objetivo,new Label("Data de inicio"),inicio,new Label("Data de fim"),fim);
    }

    private void planejarTarefa() {
        if (!permitido("Planejar Sprint")) return;
        List<String[]> listaSprints=consultar("SELECT id,nome FROM sprints WHERE status<>'ENCERRADA' ORDER BY id DESC");
        List<String[]> listaItens=consultar("SELECT id,titulo FROM itens_backlog ORDER BY prioridade,id");
        if(listaSprints.isEmpty() || listaItens.isEmpty()) { 
            aviso("Cadastre primeiro uma Sprint e um item do Backlog."); 
            return; 
        }
        ComboBox<String[]> sprint=combo(listaSprints), item=combo(listaItens);
        List<String[]> pessoas=new ArrayList<>(); pessoas.add(new String[]{
            "0","Sem responsavel"
        });
        pessoas.addAll(consultar("SELECT id,nome FROM usuarios ORDER BY nome"));
        ComboBox<String[]> responsavel=combo(pessoas);
        TextField titulo=texto("Titulo da tarefa"), descricao=texto("Descricao"), horas=texto("Estimativa em horas");
        formulario("Planejar tarefa", () -> {
            if(sprint.getValue()==null || item.getValue()==null || responsavel.getValue()==null || titulo.getText().isBlank())
                throw new IllegalArgumentException("Preencha todos os campos obrigatorios.");
            double h=Double.parseDouble(horas.getText().replace(',','.'));
            Integer idUsuario="0".equals(responsavel.getValue()[0])?null:Integer.valueOf(responsavel.getValue()[0]);
            planejamento.adicionarTarefa(titulo.getText().trim(),descricao.getText().trim(),h,
                Integer.parseInt(sprint.getValue()[0]),Integer.parseInt(item.getValue()[0]),idUsuario);
            mostrarPainel("Tarefas");
        },new Label("Sprint"),sprint,new Label("Item do Backlog"),item,titulo,descricao,horas,
          new Label("Responsavel"),responsavel);
    }

    private ComboBox<String[]> combo(List<String[]> linhas) {
        ComboBox<String[]> cb=new ComboBox<>();
        cb.getItems().addAll(linhas);
        cb.setCellFactory(l -> new ListCell<>() {
            @Override protected void updateItem(String[] v, boolean vazio) {
                super.updateItem(v,vazio); setText(vazio || v==null?null:v[0]+" - "+v[1]);
            }
        });
        cb.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(String[] v, boolean vazio) {
                super.updateItem(v,vazio); setText(vazio || v==null?null:v[0]+" - "+v[1]);
            }
        });
        cb.setMaxWidth(Double.MAX_VALUE);
        if(!linhas.isEmpty()) cb.setValue(linhas.get(0));
        return cb;
    }

    private void paginaTarefas() {
        cabecalho("Tarefas", "Acompanhe o andamento e atualize os status.");
        List<String[]> linhas=consultar("SELECT t.id,t.titulo,s.nome,t.status,t.estimativa_horas,COALESCE(u.nome,'Nao definido') FROM tarefas t JOIN sprints s ON s.id=t.sprint_id LEFT JOIN usuarios u ON u.id=t.usuario_id ORDER BY t.id DESC");
        TableView<String[]> tabela=tabela(new String[]{
            "ID","Titulo","Sprint","Status","Horas","Responsavel"
        },linhas);
        conteudo.getChildren().add(tabela);
        HBox acoes=new HBox(10);
        ComboBox<String> status=new ComboBox<>(); status.getItems().addAll("A FAZER","EM ANDAMENTO","CONCLUÍDA"); status.setValue("EM ANDAMENTO");
        Button atualizar=primario("Atualizar status da tarefa selecionada");
        atualizar.setOnAction(e -> {
            if (!permitido("Atualizar tarefa")) { 
                aviso("Acesso negado."); 
                return; 
            }
            String[] selecionada=tabela.getSelectionModel().getSelectedItem();
            if(selecionada==null) { 
                aviso("Selecione uma tarefa na tabela."); 
                return; 
            }
            if(tarefas.alterarStatus(Integer.parseInt(selecionada[0]),status.getValue(),sessao)) mostrarPainel("Tarefas");
            else erro("Nao foi possivel atualizar a tarefa. Desenvolvedores so podem alterar suas proprias tarefas.");
        });
        acoes.getChildren().addAll(status,atualizar); conteudo.getChildren().add(acoes);
    }

    private void paginaUsuarios() {
        if (!permitido("Usuarios")) { 
            aviso("Acesso negado."); 
            return; 
        }
        cabecalho("Gerenciar membros", "Cadastro, exclusao e alteracao de cargo (Product Owner).");
        TableView<String[]> tabela=tabela(new String[]{"ID","Nome","E-mail","Cargo"},
            consultar("SELECT id,nome,email,cargo FROM usuarios ORDER BY id"));
        conteudo.getChildren().add(tabela);
        if (!permitido("Cadastrar usuario")) return;
        HBox acoes=new HBox(10);
        Button cadastrar=primario("+ Novo membro"); 
        cadastrar.setOnAction(e -> novoUsuario());
        Button cargo=primario("Alterar cargo"); 
        cargo.setOnAction(e -> alterarCargo(tabela.getSelectionModel().getSelectedItem()));
        Button excluir=primario("Excluir membro"); 
        excluir.setOnAction(e -> excluirUsuario(tabela.getSelectionModel().getSelectedItem()));
        acoes.getChildren().addAll(cadastrar,cargo,excluir); 
        conteudo.getChildren().add(acoes);
    }

    private ComboBox<String> cargos() {
        ComboBox<String> cb=new ComboBox<>(); 
        cb.getItems().addAll("Product Owner","Scrum Master","Desenvolvedor");
        cb.setValue("Desenvolvedor"); 
        cb.setMaxWidth(Double.MAX_VALUE); return cb;
    }

    private void novoUsuario() {
        if (!permitido("Cadastrar usuario")) return;
        TextField nome=texto("Nome"), email=texto("E-mail"); PasswordField senha=senha("Senha");
        ComboBox<String> cargo=cargos();
        formulario("Cadastrar membro", () -> {
            if (!usuarios.salvar(new Usuario(0,nome.getText().trim(),email.getText().trim(),senha.getText(),cargo.getValue())))
                throw new IllegalArgumentException("Nao foi possivel cadastrar. Confira os dados e o e-mail.");
            mostrarPainel("Usuarios");
        },nome,email,senha,new Label("Cargo"),cargo);
    }

    private void alterarCargo(String[] selecionado) {
        if (!permitido("Alterar cargo")) return;
        if(selecionado==null) { 
            aviso("Selecione um membro."); 
            return; 
        }
        int id=Integer.parseInt(selecionado[0]);
        if(id==sessao.getId()) { 
            aviso("Nao e permitido alterar seu proprio cargo durante a sessao."); 
            return; 
        }
        ComboBox<String> novo=cargos(); novo.setValue(selecionado[3]);
        formulario("Alterar cargo de " + selecionado[1], () -> {
            if(!usuarios.alterarCargo(id,novo.getValue())) throw new IllegalArgumentException("Alteracao recusada. Confira se existe outro Product Owner.");
            mostrarPainel("Usuarios");
        },new Label("Novo cargo"),novo);
    }

    private void excluirUsuario(String[] selecionado) {
        if (!permitido("Excluir usuario")) return;
        if(selecionado==null) { 
            aviso("Selecione um membro."); 
            return; 
        }
        int id=Integer.parseInt(selecionado[0]);
        if(id==sessao.getId()) { 
            aviso("Nao e permitido excluir sua propria conta durante a sessao."); 
            return; 
        }
        PasswordField senha=senha("Senha do membro selecionado");
        formulario("Excluir " + selecionado[1], () -> {
            if(!usuarios.excluir(id,senha.getText())) throw new IllegalArgumentException("Senha incorreta ou exclusao nao permitida.");
            mostrarPainel("Usuarios");
        },new Label("A exclusao exige a senha do proprio membro."),senha);
    }

    private void formulario(String titulo, Acao acao, Node... campos) {
        Dialog<Void> dialog=new Dialog<>(); 
        dialog.setTitle(titulo); 
        dialog.setHeaderText(titulo);
        VBox area=new VBox(10); 
        area.setPadding(new Insets(16)); 
        area.setPrefWidth(420);
        area.getChildren().addAll(campos);
        dialog.getDialogPane().setContent(area);
        ButtonType salvar=new ButtonType("Salvar",ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(salvar,ButtonType.CANCEL);
        Button botao=(Button)dialog.getDialogPane().lookupButton(salvar);
        botao.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try { 
                acao.executar(); 
                dialog.close(); 
            }
            catch (NumberFormatException ex) { 
                e.consume(); 
                aviso("Informe um numero valido."); 
            }
            catch (Exception ex) { 
                e.consume(); 
                aviso(ex.getMessage()==null?"Nao foi possivel salvar.":ex.getMessage()); 
            }
        });
        dialog.showAndWait();
    }

    @FunctionalInterface private interface Acao { void executar() throws Exception; }
    private TextField texto(String dica) { 
        TextField f=new TextField(); 
        f.setPromptText(dica); 
        f.setMaxWidth(Double.MAX_VALUE); 
        return f; 
    }
    private PasswordField senha(String dica) { 
        PasswordField f=new PasswordField(); 
        f.setPromptText(dica); 
        f.setMaxWidth(Double.MAX_VALUE); 
        return f; 
    }
    private Button primario(String texto) { 
        Button b=new Button(texto); 
        b.getStyleClass().add("primary-button"); 
        return b; 
    }
    private void aviso(String msg) { 
        new Alert(Alert.AlertType.INFORMATION,msg,ButtonType.OK).showAndWait(); 
    }
    private void erro(String msg) { 
        new Alert(Alert.AlertType.ERROR,msg,ButtonType.OK).showAndWait(); 
    }
    public static void main(String[] args) { 
        launch(args); 
    }
}
