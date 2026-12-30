package com.projectsevenhavens.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.logging.Logger;

import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

import com.projectsevenhavens.ProjectSevenHavens;

public abstract class Database {

	protected final Logger log;
	protected final String dbprefix;
	protected Connection connection = null;

	public Database(final Logger log, final String dbprefix) {
		this.log = log;
		this.dbprefix = dbprefix;
	}

	/**
	 * Print information to console.
	 *
	 * @param message The string to print to console
	 */
	protected void printInfo(final String message) {
		this.log.info(this.dbprefix + message);
	}

	/**
	 * Print error to console.
	 *
	 * @param message The string to print to console
	 * @param severe If {@param severe} is true print an error, else print a
	 *            warning
	 */
	protected void printErr(final String message, final boolean severe) {
		if (severe) {
			this.log.severe(this.dbprefix + message);
		} else {
			this.log.warning(this.dbprefix + message);
		}
	}

	/**
	 * Returns the current Connection.
	 *
	 * @return Connection if exists, else null
	 */
	public Connection getConnection() {
		return this.connection;
	}

	/**
	 * Opens connection to Database.
	 *
	 * @return Connection if successful
	 */
	abstract Connection open();

    public Connection openTransactionConnection() throws SQLException {
        throw new SQLException("Independent transactions unavailable for this database");
    }

	/**
	 * Keep player writes in submission order. A server reload cancels Bukkit jobs,
	 * so the connection owns the queue and close drains it before disconnecting.
	 * Work must only touch JDBC and captured values, never wait on the server thread.
	 */
	@FunctionalInterface
	public interface Work<T> {
		T run(Connection connection) throws SQLException;
	}

	private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
	private boolean scheduled;
	private boolean accepting = true;
	private volatile boolean closed;

	public <T> CompletableFuture<T> submit(Work<T> action) {
		CompletableFuture<T> result = new CompletableFuture<>();
		synchronized (pending) {
			if (!accepting) return CompletableFuture.failedFuture(new SQLException("Database closed"));
			pending.add(() -> {
				try {
					result.complete(action.run(connected()));
				} catch (SQLException | RuntimeException failure) {
					log.log(Level.SEVERE, dbprefix + "Database operation failed", failure);
					result.completeExceptionally(failure);
				}
			});
			if (scheduled) return result;
			scheduled = true;
		}
		if (ProjectSevenHavens.plugin.isEnabled()) {
			try {
				ProjectSevenHavens.plugin.getServer().getScheduler().runTaskAsynchronously(ProjectSevenHavens.plugin, this::flush);
				return result;
			} catch (org.bukkit.plugin.IllegalPluginAccessException stopping) {
				// Plugin shutdown can start between the enabled check and scheduling.
			}
		}
		flush();
		return result;
	}

	public synchronized void flush() {
		while (true) {
			Runnable task;
			synchronized (pending) {
				task = pending.poll();
				if (task == null) {
					scheduled = false;
					return;
				}
			}
			task.run();
		}
	}

	private Connection connected() throws SQLException {
		if (connection == null || connection.isClosed()) {
			if (closed || open() == null) throw new SQLException("No open database connection");
		}
		return connection;
	}

	/** A failed rollback or mode change leaves the transaction state unknown. Never reuse that connection. */
	synchronized void discardConnection(Connection failed, Throwable primary) {
		if (connection == failed) connection = null;
		try {
			failed.close();
		} catch (SQLException | RuntimeException closeFailure) {
			if (closeFailure != primary) primary.addSuppressed(closeFailure);
		}
	}

	public synchronized void close() {
		synchronized (pending) {
			if (!accepting) return;
			accepting = false;
		}
		try {
			// Already queued writes may still need to reconnect after a failed transaction.
			flush();
		} finally {
			closed = true;
			if (connection != null) {
				try {
					connection.close();
				} catch (SQLException | RuntimeException e) {
					log.log(Level.SEVERE, dbprefix + "Could not close connection", e);
				} finally {
					connection = null;
				}
			}
		}
	}

	public void modifyQuery(final String query, final Object... args) {
		modifyQueryAsync(query, args);
	}

	public void modifyQueryAsync(final String query, final Object... args) {
		Object[] values = args == null ? null : args.clone();
		submit(db -> {
			try (PreparedStatement statement = prepare(db, query, values)) {
				return statement.execute();
			}
		});
	}

	public synchronized void modifyQuerySync(final String query, final Object... args) {
		flush();
		try (PreparedStatement statement = prepare(connected(), query, args)) {
			statement.execute();
		} catch (SQLException e) {
			log.log(Level.SEVERE, dbprefix + "Could not save data", e);
		}
	}

	private static PreparedStatement prepare(Connection db, String sql, Object[] args) throws SQLException {
		PreparedStatement statement = db.prepareStatement(sql);
		try {
			if (args != null) {
				for (int i = 0; i < args.length; i++) {
					if (args[i] == null) statement.setNull(i + 1, java.sql.Types.NULL);
					else statement.setObject(i + 1, args[i]);
				}
			}
			return statement;
		} catch (SQLException | RuntimeException failure) {
			statement.close();
			throw failure;
		}
	}

	/** Callers must close the returned result. */
	public synchronized ResultSet readQuery(final String query, final Object... args) {
		flush();
		try {
			PreparedStatement statement = prepare(connected(), query, args);
			try {
				statement.closeOnCompletion();
				return statement.executeQuery();
			} catch (SQLException failure) {
				statement.close();
				throw failure;
			}
		} catch (SQLException e) {
			log.log(Level.SEVERE, dbprefix + "Could not read data", e);
			return null;
		}
	}

	/** JDBC treats '_' and '%' as metadata wildcards. Only a literal table in this catalog counts. */
	public synchronized boolean tableExists(String table) {
		if (table == null) return false;
		try {
			Connection db = connected();
			try (ResultSet rows = db.getMetaData().getTables(db.getCatalog(), null, table, null)) {
				while (rows.next()) {
					if (table.equalsIgnoreCase(rows.getString("TABLE_NAME"))) return true;
				}
			}
		} catch (SQLException e) {
			log.log(Level.SEVERE, dbprefix + "Could not check table", e);
		}
		return false;
	}

	/** Migration callers must distinguish a missing column from a failed metadata query. */
	static boolean columnExists(Connection db, String table, String column) throws SQLException {
		if (table == null || column == null) return false;
		try (ResultSet rows = db.getMetaData().getColumns(db.getCatalog(), null, table, column)) {
			while (rows.next()) {
				if (table.equalsIgnoreCase(rows.getString("TABLE_NAME"))
						&& column.equalsIgnoreCase(rows.getString("COLUMN_NAME"))) return true;
			}
			return false;
		}
	}

	public synchronized boolean columnExists(String table, String column) {
		try {
			return columnExists(connected(), table, column);
		} catch (SQLException e) {
			log.log(Level.SEVERE, dbprefix + "Could not check column", e);
			return false;
		}
	}
}
