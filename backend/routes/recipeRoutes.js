const router = require('express').Router();
const recipeController = require('../controllers/recipeController');
const { authenticateToken, optionalAuth, requireAdmin } = require('../middleware/authMiddleware');

router.get('/search', optionalAuth, recipeController.searchRecipes);
router.get('/category/:categoryId', optionalAuth, recipeController.getRecipesByCategory);
router.post('/by-ingredients', optionalAuth, recipeController.getRecipesByIngredients);

router.get('/', optionalAuth, recipeController.getRecipes);
router.get('/:id', optionalAuth, recipeController.getRecipeById);
router.post('/', authenticateToken, requireAdmin, recipeController.createRecipe);
router.put('/:id', authenticateToken, requireAdmin, recipeController.updateRecipe);
router.delete('/:id', authenticateToken, requireAdmin, recipeController.deleteRecipe);

module.exports = router;
