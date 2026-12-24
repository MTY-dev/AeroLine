package persistence;

import java.util.List;

/**
 * Class diagram: PersistenceHandler&lt;T, ID&gt;. One implementation per table.
 * Every method runs through DataBaseConnection; errors become PersistenceException.
 */
public interface PersistenceHandler<T, ID> {

    void save(T entity);

    void update(T entity);

    void delete(ID id);

    /** The entity, or null when there is none. */
    T findById(ID id);

    List<T> findAll();
}
